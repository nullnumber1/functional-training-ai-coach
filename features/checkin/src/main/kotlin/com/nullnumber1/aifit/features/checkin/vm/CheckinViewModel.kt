package com.nullnumber1.aifit.features.checkin.vm

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nullnumber1.aifit.core.ai.structured.WorkoutStreamProgress
import com.nullnumber1.aifit.core.ai.structured.WorkoutStreamStage
import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.ai.usecase.GenerationOutcome
import com.nullnumber1.aifit.core.ai.usecase.WorkoutGenerator
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.history.BodyArea
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.defaultPlaceId
import com.nullnumber1.aifit.core.model.history.lastCarriedAt
import com.nullnumber1.aifit.core.speech.Dictation
import com.nullnumber1.aifit.core.speech.DictationFailure
import com.nullnumber1.aifit.core.speech.DictationOwner
import com.nullnumber1.aifit.core.speech.DictationState
import com.nullnumber1.aifit.core.speech.DictationView
import com.nullnumber1.aifit.core.speech.SpeechDownloads
import com.nullnumber1.aifit.core.speech.SpeechModelManager
import com.nullnumber1.aifit.core.speech.SpeechModelState
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.features.checkin.CheckinReducer
import com.nullnumber1.aifit.features.checkin.CheckinUiState
import com.nullnumber1.aifit.features.checkin.generation.GenerationErrorKind
import java.time.ZoneId
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One-off navigation request from the check-in screen. */
sealed interface CheckinEvent {
  data class OpenPreview(val id: String) : CheckinEvent
}

/** One-shot dictation messages the Route shows as a snackbar (F11). */
enum class CheckinMessage {
  Microphone,
  /** The system will not ask for the microphone again; the message offers app settings. */
  MicrophonePermanentlyDenied,
  NoSpeech,
  RecognitionFailed,
  ModelDownloadFailed,
}

internal const val BYTES_PER_MB = 1_000_000.0

private const val KEY_MINUTES = "minutes"
private const val KEY_ENERGY = "energy"
private const val KEY_SORE_AREAS = "soreAreas"
private const val KEY_NOTE = "note"
private const val KEY_PLACE = "place"
private const val KEY_CARRIED = "carried"
private const val KEY_WITH_PARTNER = "withPartner"

/** Applies the #14 reducer, generates a workout (F3, F4) and dictates the note (F11). */
class CheckinViewModel(
  private val generator: WorkoutGenerator,
  private val dictation: Dictation? = null,
  private val speechModels: SpeechModelManager? = null,
  // The default serves previews and tests; production passes a registry-backed handle.
  private val savedState: SavedStateHandle = @Suppress("VisibleForTests") SavedStateHandle(),
  private val appScope: CoroutineScope = SpeechDownloads.appScope,
  private val clock: Clock = Clock.System,
  private val zone: ZoneId = ZoneId.systemDefault(),
) : ViewModel() {

  private val screen =
    MutableStateFlow(
      CheckinScreenModel(
        dictationButton = if (dictation == null) null else DictationButtonState.Idle,
      ),
    )
  private val navigation = Channel<CheckinEvent>(Channel.BUFFERED)
  private val messages = Channel<CheckinMessage>(Channel.BUFFERED)
  private val dictationOwner = dictation?.let(::DictationOwner)
  private var lastCheckin: Checkin? = null
  private var dictationView: DictationView = DictationView.Free
  private var modelBusy = false
  private var modelDownloadMb: Pair<Int, Int>? = null
  private var modelWaiting = false
  private var downloadRequested = false
  private var generationJob: Job? = null
  private var captionJob: Job? = null
  private var optionsJob: Job? = null

  val state: StateFlow<CheckinScreenModel> = screen.asStateFlow()

  val events: Flow<CheckinEvent> = navigation.receiveAsFlow()

  val messageEvents: Flow<CheckinMessage> = messages.receiveAsFlow()

  init {
    val restored = restoreForm()
    // The restored place is validated only when the options arrive; nothing is sent before that.
    screen.update {
      it.copy(form = CheckinReducer.reduce(restored, CheckinReducer.Event.OptionsRequested))
    }
    // The reducer clamps an inherited oversized draft in memory; write it back so the next
    // process death cannot put the original 600 KB note into the bundle again.
    if (savedState.get<String>(KEY_NOTE) != restored.note) savedState[KEY_NOTE] = restored.note
    dictationOwner?.let { owner ->
      viewModelScope.launch { owner.state.collect(::onDictationState) }
    }
    speechModels?.let { models -> viewModelScope.launch { models.state.collect(::onModelState) } }
    optionsJob = viewModelScope.launch { loadOptions() }
  }

  /** One snapshot of places, carried items and the history used to pre-select them (F3). */
  private suspend fun loadOptions() {
    val options =
      try {
        generator.checkinOptions()
      } catch (failure: CancellationException) {
        throw failure
      } catch (_: Exception) {
        screen.update { current ->
          current.copy(
            form = CheckinReducer.reduce(current.form, CheckinReducer.Event.OptionsFailed),
            optionsError = true,
          )
        }
        return
      }
    val placeId = defaultPlaceId(options, clock.now(), zone)
    screen.update { current ->
      val loaded =
        CheckinReducer.reduce(
          current.form,
          CheckinReducer.Event.OptionsLoaded(
            places = options.places,
            carriedPool = options.carriedPool,
            customNames = options.customNames,
            lastCarried =
              options.places.associate { place ->
                place.id to lastCarriedAt(options.workouts, place.id)
              },
            defaultPlaceId = placeId,
          ),
        )
      current.copy(form = loaded, optionsError = false)
    }
    if (screen.value.form.canGenerate) lastCheckin = screen.value.form.toCheckin()
  }

  /** Retries a failed options read; the draft is kept behind the error state. */
  fun retryOptions() {
    if (!screen.value.optionsError || optionsJob?.isActive == true) return
    screen.update {
      it.copy(form = CheckinReducer.reduce(it.form, CheckinReducer.Event.OptionsRequested))
    }
    optionsJob = viewModelScope.launch { loadOptions() }
  }

  fun onEvent(event: CheckinReducer.Event) {
    screen.update { it.copy(form = CheckinReducer.reduce(it.form, event)) }
    persist(screen.value.form)
  }

  /** Keeps the unfinished draft across process death; the reducer stays the source of truth. */
  private fun persist(form: CheckinUiState) {
    savedState[KEY_MINUTES] = form.minutes
    savedState[KEY_ENERGY] = form.energy
    savedState[KEY_SORE_AREAS] = ArrayList(form.soreAreas.map { it.name })
    savedState[KEY_NOTE] = form.note
    savedState[KEY_PLACE] = form.selectedPlaceId
    savedState[KEY_CARRIED] = ArrayList(form.carried.map(EquipmentRef::asText))
    savedState[KEY_WITH_PARTNER] = form.withPartner
  }

  /** Restores saved fields by replaying the same events the user produced. */
  private fun restoreForm(): CheckinUiState {
    val events =
      buildList<CheckinReducer.Event> {
        savedState.get<Int>(KEY_MINUTES)?.let { add(CheckinReducer.Event.MinutesSelected(it)) }
        savedState.get<Int>(KEY_ENERGY)?.let { add(CheckinReducer.Event.EnergySelected(it)) }
        savedState.get<List<String>>(KEY_SORE_AREAS).orEmpty().forEach { name ->
          BodyArea.entries
            .firstOrNull { it.name == name }
            ?.let { add(CheckinReducer.Event.AreaToggled(it)) }
        }
        savedState.get<String>(KEY_NOTE)?.let { add(CheckinReducer.Event.NoteChanged(it)) }
        savedState.get<String>(KEY_PLACE)?.let { add(CheckinReducer.Event.PlaceSelected(it)) }
        if (savedState.get<Boolean>(KEY_WITH_PARTNER) == true) {
          add(CheckinReducer.Event.PartnerToggled)
        }
        val carried =
          savedState.get<List<String>>(KEY_CARRIED).orEmpty().mapNotNull { text ->
            runCatching { EquipmentRef.fromText(text) }.getOrNull()
          }
        add(CheckinReducer.Event.CarriedRestored(carried.toSet()))
      }
    return events.fold(CheckinUiState(), CheckinReducer::reduce)
  }

  private fun CheckinUiState.toCheckin(): Checkin =
    Checkin(
      minutes = checkNotNull(minutes) { "invariant: canGenerate requires minutes" },
      energy = energy,
      soreAreas = soreAreas.toList(),
      note = note.ifBlank { null },
      placeId = selectedPlaceId,
      carried = carried,
      withPartner = withPartner,
    )

  /** Nothing is sent while the duration is missing or a request is in flight. */
  fun generate() {
    val current = screen.value
    if (!current.form.canGenerate) return
    launchGeneration(current.form.toCheckin())
  }

  fun retry() {
    lastCheckin?.let(::launchGeneration)
  }

  /** Abort an in-flight request: no error, no navigation, and the draft stays on screen. */
  fun cancel() {
    screen.update {
      it.copy(
        generating = false,
        lateGenerating = false,
        generationProgress = null,
        generationElapsedSeconds = null,
      )
    }
    captionJob?.cancel()
    captionJob = null
    generationJob?.cancel()
    generationJob = null
  }

  /** Leave the failure banner and return to the draft already on screen. */
  fun dismissError() {
    screen.update { it.copy(error = null) }
  }

  private fun launchGeneration(checkin: Checkin) {
    // Two presses in one frame must not abort the first request and leave the spinner running:
    // cancel() is the only place that aborts a request.
    if (screen.value.generating || generationJob?.isActive == true) return
    lastCheckin = checkin
    generationJob = viewModelScope.launch { runGeneration(checkin) }
  }

  fun onDictate() {
    when (val button = screen.value.dictationButton ?: return) {
      DictationButtonState.Idle -> dictationOwner?.start()
      DictationButtonState.Recording -> dictationOwner?.stop()
      DictationButtonState.Busy -> Unit
    }
  }

  fun onDictationPermissionDenied(permanent: Boolean = false) {
    messages.trySend(
      if (permanent) CheckinMessage.MicrophonePermanentlyDenied else CheckinMessage.Microphone,
    )
  }

  fun downloadModel() {
    updateScreen { it.copy(modelDownloadDialog = false) }
    val models = speechModels ?: return
    downloadRequested = true
    SpeechDownloads.start(models, appScope)
  }

  fun dismissModelDownload() {
    updateScreen { it.copy(modelDownloadDialog = false) }
  }

  override fun onCleared() {
    dictationOwner?.release()
  }

  private suspend fun runGeneration(checkin: Checkin) {
    screen.update {
      it.copy(
        generating = true,
        lateGenerating = false,
        error = null,
        generationProgress = WorkoutStreamProgress(WorkoutStreamStage.Connecting),
        generationElapsedSeconds = 0,
      )
    }
    // One timer drives both the elapsed seconds and the late caption; the screen stays stateless.
    val caption = viewModelScope.launch {
      while (true) {
        delay(ELAPSED_TICK_MS)
        screen.update { current ->
          if (!current.generating) {
            current
          } else {
            val next = (current.generationElapsedSeconds ?: 0) + 1
            current.copy(
              generationElapsedSeconds = next,
              lateGenerating = current.lateGenerating || next >= LATE_CAPTION_SECONDS,
            )
          }
        }
      }
    }
    captionJob = caption
    try {
      val outcome = runCatching {
        generator.generate(
          checkin,
          onProgress = { update ->
            screen.update { current ->
              if (current.generating) current.copy(generationProgress = update) else current
            }
          },
        )
      }
        .getOrElse { failure ->
          if (failure is CancellationException) throw failure
          // A broken transport must not leave the screen stuck in progress (F4).
          GenerationOutcome.Failed(AiFailureKind.Server, listOf(failure.message.orEmpty()))
        }
      when (outcome) {
        is GenerationOutcome.Generated -> {
          navigation.send(CheckinEvent.OpenPreview(outcome.workoutId))
          clearGeneration()
        }
        GenerationOutcome.NotConfigured -> clearGeneration(GenerationErrorKind.NotConfigured)
        is GenerationOutcome.Failed -> clearGeneration(outcome.kind.toGenerationErrorKind())
      }
    } finally {
      caption.cancel()
      if (captionJob === caption) captionJob = null
      if (generationJob === coroutineContext[Job]) generationJob = null
    }
  }

  private fun clearGeneration(error: GenerationErrorKind? = null) {
    screen.update {
      it.copy(
        generating = false,
        lateGenerating = false,
        generationProgress = null,
        generationElapsedSeconds = null,
        error = error,
      )
    }
  }

  private fun onDictationState(view: DictationView) {
    dictationView = view
    when (view) {
      is DictationView.Own -> {
        val state = view.state
        when (state) {
          is DictationState.Recognized -> {
            appendRecognized(state.text)
            dictationOwner?.consume()
          }
          is DictationState.Failed -> {
            reportFailure(state.reason)
            dictationOwner?.consume()
          }
          else -> updateDictationButton()
        }
      }
      DictationView.Free -> updateDictationButton()
      DictationView.Foreign -> updateDictationButton()
    }
  }

  /** Dictation adds to the draft instead of replacing what the user has typed. */
  private fun appendRecognized(text: String) {
    val existing = screen.value.form.note
    val appended = if (existing.isBlank()) text else "${existing.trimEnd()} $text"
    onEvent(CheckinReducer.Event.NoteChanged(appended))
  }

  private fun reportFailure(reason: DictationFailure) {
    when (reason) {
      // The dialog explains the missing model; a snackbar on top of it would be redundant.
      DictationFailure.ModelMissing -> updateScreen { it.copy(modelDownloadDialog = true) }
      DictationFailure.Microphone -> messages.trySend(CheckinMessage.Microphone)
      DictationFailure.NoSpeech -> messages.trySend(CheckinMessage.NoSpeech)
      DictationFailure.Recognition -> messages.trySend(CheckinMessage.RecognitionFailed)
    }
  }

  private fun onModelState(value: SpeechModelState) {
    modelBusy = value is SpeechModelState.Downloading || value is SpeechModelState.Installing
    modelWaiting = value is SpeechModelState.WaitingForConnection
    modelDownloadMb =
      if (value is SpeechModelState.Downloading) {
        value.downloadedBytes.toMb() to value.totalBytes.toMb()
      } else {
        null
      }
    updateScreen { it.copy(modelDownloadMb = modelDownloadMb, modelWaiting = modelWaiting) }
    updateDictationButton()
    // A StateFlow replays its last value; only a failure of our own download is worth reporting.
    if (value is SpeechModelState.Failed && downloadRequested) {
      downloadRequested = false
      messages.trySend(CheckinMessage.ModelDownloadFailed)
    }
  }

  private fun updateDictationButton() {
    val button =
      if (dictation == null) {
        null
      } else {
        when {
          modelBusy -> DictationButtonState.Busy
          else -> {
            val current = dictationView
            when (current) {
              DictationView.Foreign -> DictationButtonState.Busy
              DictationView.Free -> DictationButtonState.Idle
              is DictationView.Own -> {
                val state = current.state
                when (state) {
                  is DictationState.Recording -> DictationButtonState.Recording
                  is DictationState.Recognizing -> DictationButtonState.Busy
                  else -> DictationButtonState.Idle
                }
              }
            }
          }
        }
      }
    updateScreen { it.copy(dictationButton = button) }
  }

  private fun updateScreen(transform: (CheckinScreenModel) -> CheckinScreenModel) {
    screen.update(transform)
  }

  private fun Long.toMb(): Int = (this / BYTES_PER_MB).roundToInt()

  private companion object {
    const val ELAPSED_TICK_MS = 1_000L
    const val LATE_CAPTION_SECONDS = 10
  }
}
