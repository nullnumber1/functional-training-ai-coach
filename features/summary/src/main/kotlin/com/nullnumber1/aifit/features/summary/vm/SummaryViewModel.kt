package com.nullnumber1.aifit.features.summary.vm

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nullnumber1.aifit.core.ai.usecase.CoachJournalUpdater
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.model.limitFreeText
import com.nullnumber1.aifit.core.speech.Dictation
import com.nullnumber1.aifit.core.speech.DictationFailure
import com.nullnumber1.aifit.core.speech.DictationOwner
import com.nullnumber1.aifit.core.speech.DictationState
import com.nullnumber1.aifit.core.speech.DictationView
import com.nullnumber1.aifit.core.speech.SpeechDownloads
import com.nullnumber1.aifit.core.speech.SpeechModelManager
import com.nullnumber1.aifit.core.speech.SpeechModelState
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.features.summary.BlockSummary
import com.nullnumber1.aifit.features.summary.SummaryReducer
import com.nullnumber1.aifit.features.summary.SummaryReducer.Event
import com.nullnumber1.aifit.features.summary.SummaryUiState
import com.nullnumber1.aifit.features.summary.SummaryUiState.Companion.MAX_EFFORT
import com.nullnumber1.aifit.features.summary.SummaryUiState.Companion.MIN_EFFORT
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

internal const val KEY_EFFORT = "effort"
internal const val KEY_HOW_IT_WENT = "howItWent"
internal const val KEY_BLOCK_RATINGS = "blockRatings"

internal const val BYTES_PER_MB = 1_000_000.0

/** One-shot navigation of the summary screen (F10). */
enum class SummaryNavigation {
  Done,
}

/** One-shot dictation messages the Route shows as a snackbar (F11). */
enum class SummaryMessage {
  Microphone,
  NoSpeech,
  RecognitionFailed,
  ModelDownloadFailed,
}

/**
 * State of the connected summary screen. [blockKinds] let the Route resolve block labels;
 * [modelDownloadMb] is a downloaded/total pair in whole MB.
 */
sealed interface SummaryVmUiState {
  data object Loading : SummaryVmUiState

  /** Reading the workout failed; [SummaryViewModel.retryLoad] tries again. */
  data object Error : SummaryVmUiState

  data class Ready(
    val summary: SummaryUiState,
    val blockKinds: List<BlockKind>,
    val saveError: Boolean = false,
    val dictationButton: DictationButtonState = DictationButtonState.Idle,
    val modelDownloadDialog: Boolean = false,
    val modelDownloadMb: Pair<Int, Int>? = null,
  ) : SummaryVmUiState
}

/** Loads and saves one workout (F10) and transcribes dictated notes into "how it went" (F11). */
class SummaryViewModel(
  private val workoutId: String,
  private val workouts: WorkoutRepository,
  private val journal: CoachJournalUpdater,
  private val clock: Clock,
  zone: ZoneId,
  private val savedStateHandle: SavedStateHandle,
  private val appScope: CoroutineScope,
  private val dictation: Dictation,
  private val speechModels: SpeechModelManager,
) : ViewModel() {

  private val mutableState = MutableStateFlow<SummaryVmUiState>(SummaryVmUiState.Loading)
  val state: StateFlow<SummaryVmUiState> = mutableState.asStateFlow()

  private val navigation = Channel<SummaryNavigation>(Channel.BUFFERED)
  val events: Flow<SummaryNavigation> = navigation.receiveAsFlow()

  private val messages = Channel<SummaryMessage>(Channel.BUFFERED)
  val messageEvents: Flow<SummaryMessage> = messages.receiveAsFlow()

  private var saving = false
  private var alreadyCompleted = false
  private val dictationOwner = DictationOwner(dictation)
  private var dictationView: DictationView = DictationView.Free
  private var modelBusy = false
  private var modelDownloadMb: Pair<Int, Int>? = null
  private var downloadRequested = false

  init {
    viewModelScope.launch { load() }
    viewModelScope.launch { dictationOwner.state.collect(::onDictationState) }
    viewModelScope.launch { speechModels.state.collect(::onModelState) }
  }

  /** Repeats a failed read; ignored in any other state. */
  fun retryLoad() {
    if (mutableState.value != SummaryVmUiState.Error) return
    mutableState.value = SummaryVmUiState.Loading
    viewModelScope.launch { load() }
  }

  /** Applies one user action; only [Event.Save] needs a coroutine. */
  fun onEvent(event: Event) {
    if (event == Event.Save) {
      viewModelScope.launch { save() }
      return
    }
    val current = mutableState.value
    if (current is SummaryVmUiState.Ready) {
      val updated = current.copy(summary = SummaryReducer.reduce(current.summary, event))
      mutableState.value = updated
      persist(updated.summary)
    }
  }

  fun onDictate() {
    when ((mutableState.value as? SummaryVmUiState.Ready)?.dictationButton ?: return) {
      DictationButtonState.Idle -> dictationOwner.start()
      DictationButtonState.Recording -> dictationOwner.stop()
      DictationButtonState.Busy -> Unit
    }
  }

  fun onDictationPermissionDenied() {
    messages.trySend(SummaryMessage.Microphone)
  }

  fun downloadModel() {
    updateReady { it.copy(modelDownloadDialog = false) }
    downloadRequested = true
    SpeechDownloads.start(speechModels, appScope)
  }

  fun dismissModelDownload() {
    updateReady { it.copy(modelDownloadDialog = false) }
  }

  override fun onCleared() {
    dictationOwner.release()
  }

  private suspend fun load() {
    val record =
      try {
        workouts.get(workoutId)
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (_: Exception) {
        mutableState.value = SummaryVmUiState.Error
        return
      }
    if (record == null || record.status == WorkoutStatus.Cancelled) {
      // A cancelled workout has no feedback to collect; leave at once (F10, #372). The run screen
      // opens this route with the same navigation event it uses after Finish.
      navigation.send(SummaryNavigation.Done)
      return
    }
    alreadyCompleted = record.status == WorkoutStatus.Completed
    val blockKinds = record.plan.blocks.map { it.kind }
    val ratings = decodeRatings(savedStateHandle.get<List<String>>(KEY_BLOCK_RATINGS).orEmpty())
    val savedHowItWent = savedStateHandle.get<String>(KEY_HOW_IT_WENT)
    val howItWent = savedHowItWent.orEmpty().limitFreeText()
    // An inherited oversized draft is clamped in memory; write it back so the next process
    // death cannot put the original text into the bundle again.
    if (savedHowItWent != null && savedHowItWent != howItWent) {
      savedStateHandle[KEY_HOW_IT_WENT] = howItWent
    }
    mutableState.value =
      SummaryVmUiState.Ready(
        summary =
          SummaryUiState(
            workoutTitle = record.plan.title,
            blocks =
              blockKinds.mapIndexed { index, _ ->
                BlockSummary(title = "", rating = ratings[index])
              },
            effort = savedStateHandle.get<Int>(KEY_EFFORT)?.takeIf { it in MIN_EFFORT..MAX_EFFORT },
            howItWent = howItWent,
          ),
        blockKinds = blockKinds,
        modelDownloadMb = modelDownloadMb,
      )
    // StateFlow collectors may have published dictation or model state while Loading.
    updateDictationButton()
    if (alreadyCompleted) {
      navigation.send(SummaryNavigation.Done)
    }
  }

  private suspend fun save() {
    val current = mutableState.value
    if (alreadyCompleted || saving) return
    if (current !is SummaryVmUiState.Ready || !current.summary.canSave) return
    save(current)
  }

  private suspend fun save(current: SummaryVmUiState.Ready) {
    saving = true
    mutableState.value = current.copy(saveError = false)
    val effort = checkNotNull(current.summary.effort) { "invariant: canSave requires an effort" }
    val feedback =
      Feedback(
        effort = effort,
        howItWent = current.summary.howItWent.ifBlank { null },
        blockRatings = ratings(current.summary),
      )
    val written =
      try {
        workouts.complete(workoutId, feedback, clock.now())
        true
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (_: Exception) {
        false
      }
    if (!written) {
      saving = false
      updateSaveError(failed = true)
      return
    }
    // The journal outlives this screen: it must not be tied to viewModelScope.
    appScope.launch {
      try {
        journal.updateIfDue()
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (_: Exception) {
        // F10 ignores the journal outcome; a background failure must not escape appScope.
      }
    }
    navigation.send(SummaryNavigation.Done)
  }

  private fun ratings(summary: SummaryUiState): Map<Int, BlockRating> =
    summary.blocks
      .mapIndexedNotNull { index, block ->
        block.rating?.let { index to it }
      }
      .toMap()

  /** Keeps the unfinished draft across process death (coordinator's review of #94). */
  private fun persist(summary: SummaryUiState) {
    savedStateHandle[KEY_EFFORT] = summary.effort
    savedStateHandle[KEY_HOW_IT_WENT] = summary.howItWent
    savedStateHandle[KEY_BLOCK_RATINGS] =
      ArrayList(
        summary.blocks.mapIndexedNotNull { index, block ->
          block.rating?.let { "$index:${it.name}" }
        },
      )
  }

  private fun decodeRatings(encoded: List<String>): Map<Int, BlockRating> =
    encoded
      .mapNotNull { entry ->
        val parts = entry.split(':', limit = 2)
        val index = parts.getOrNull(0)?.toIntOrNull()
        val rating =
          parts.getOrNull(1)?.let { name -> BlockRating.entries.firstOrNull { it.name == name } }
        if (index != null && rating != null) index to rating else null
      }
      .toMap()

  private fun updateSaveError(failed: Boolean) {
    val current = mutableState.value
    if (current is SummaryVmUiState.Ready) {
      mutableState.value = current.copy(saveError = failed)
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
            dictationOwner.consume()
          }
          is DictationState.Failed -> {
            reportFailure(state.reason)
            dictationOwner.consume()
          }
          else -> updateDictationButton()
        }
      }
      DictationView.Free -> updateDictationButton()
      DictationView.Foreign -> updateDictationButton()
    }
  }

  private fun appendRecognized(text: String) {
    val current = mutableState.value as? SummaryVmUiState.Ready ?: return
    val existing = current.summary.howItWent
    val appended = if (existing.isBlank()) text else "${existing.trimEnd()} $text"
    onEvent(Event.HowItWentChanged(appended))
  }

  private fun reportFailure(reason: DictationFailure) {
    when (reason) {
      DictationFailure.ModelMissing -> updateReady { it.copy(modelDownloadDialog = true) }
      DictationFailure.Microphone -> messages.trySend(SummaryMessage.Microphone)
      DictationFailure.NoSpeech -> messages.trySend(SummaryMessage.NoSpeech)
      DictationFailure.Recognition -> messages.trySend(SummaryMessage.RecognitionFailed)
    }
  }

  private fun onModelState(value: SpeechModelState) {
    modelBusy = value is SpeechModelState.Downloading || value is SpeechModelState.Installing
    modelDownloadMb =
      if (value is SpeechModelState.Downloading) {
        value.downloadedBytes.toMb() to value.totalBytes.toMb()
      } else {
        null
      }
    updateReady { it.copy(modelDownloadMb = modelDownloadMb) }
    updateDictationButton()
    // A StateFlow replays its last value; only a failure of our own download is worth reporting.
    if (value is SpeechModelState.Failed && downloadRequested) {
      downloadRequested = false
      messages.trySend(SummaryMessage.ModelDownloadFailed)
    }
  }

  private fun updateDictationButton() {
    val button =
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
    updateReady { it.copy(dictationButton = button) }
  }

  private fun updateReady(transform: (SummaryVmUiState.Ready) -> SummaryVmUiState.Ready) {
    val current = mutableState.value
    if (current is SummaryVmUiState.Ready) {
      mutableState.value = transform(current)
    }
  }

  private fun Long.toMb(): Int = (this / BYTES_PER_MB).roundToInt()
}
