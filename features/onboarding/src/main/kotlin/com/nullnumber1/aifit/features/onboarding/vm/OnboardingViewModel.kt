package com.nullnumber1.aifit.features.onboarding.vm

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nullnumber1.aifit.core.ai.client.AiConfig
import com.nullnumber1.aifit.core.ai.client.AiError
import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.ai.usecase.ChatClientProvider
import com.nullnumber1.aifit.core.ai.usecase.ConnectionChecker
import com.nullnumber1.aifit.core.ai.usecase.ConnectionResult
import com.nullnumber1.aifit.core.ai.usecase.failureKind
import com.nullnumber1.aifit.core.data.inventory.EquipmentPoolRepository
import com.nullnumber1.aifit.core.data.place.PlaceRepository
import com.nullnumber1.aifit.core.data.profile.MAX_FREQUENCY
import com.nullnumber1.aifit.core.data.profile.MIN_FREQUENCY
import com.nullnumber1.aifit.core.data.profile.Profile
import com.nullnumber1.aifit.core.data.profile.ProfileRepository
import com.nullnumber1.aifit.core.data.settings.AiSettings
import com.nullnumber1.aifit.core.data.settings.SettingsRepository
import com.nullnumber1.aifit.core.data.settings.normalizeAiBaseUrl
import com.nullnumber1.aifit.core.model.CustomEquipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.limitFreeText
import com.nullnumber1.aifit.core.model.limitInventoryNote
import com.nullnumber1.aifit.core.speech.Dictation
import com.nullnumber1.aifit.core.speech.DictationFailure
import com.nullnumber1.aifit.core.speech.DictationOwner
import com.nullnumber1.aifit.core.speech.DictationState
import com.nullnumber1.aifit.core.speech.DictationView
import com.nullnumber1.aifit.core.speech.SpeechDownloads
import com.nullnumber1.aifit.core.speech.SpeechModelFailure
import com.nullnumber1.aifit.core.speech.SpeechModelManager
import com.nullnumber1.aifit.core.speech.SpeechModelState
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.component.SpeechDownloadFailure
import com.nullnumber1.aifit.core.ui.component.SpeechDownloadStatus
import com.nullnumber1.aifit.core.ui.place.EquipmentItemUi
import com.nullnumber1.aifit.core.ui.place.PlaceDraft
import com.nullnumber1.aifit.features.onboarding.ConnectionCheckUi
import com.nullnumber1.aifit.features.onboarding.ConnectionFailure
import com.nullnumber1.aifit.features.onboarding.OnboardingEvent
import com.nullnumber1.aifit.features.onboarding.OnboardingReducer
import com.nullnumber1.aifit.features.onboarding.OnboardingStep
import com.nullnumber1.aifit.features.onboarding.OnboardingUiState
import com.nullnumber1.aifit.features.onboarding.validateBaseUrlUi
import java.time.ZoneId
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** One-shot navigation out of the completed onboarding flow (F1). */
enum class OnboardingNavigation {
  Done,
}

internal const val KEY_STEP = "step"
internal const val KEY_SEED = "seed"
internal const val KEY_FREQUENCY = "frequency"
internal const val KEY_PLACES = "places"
internal const val KEY_BASE_URL = "baseUrl"
internal const val KEY_MODEL = "model"

/** One-shot dictation messages the Route shows as a snackbar (F11). */
enum class OnboardingMessage {
  Microphone,
  /** The system will not ask for the microphone again; the message offers app settings. */
  MicrophonePermanentlyDenied,
  NoSpeech,
  RecognitionFailed,
}

/** Snapshot read once on load: storage values and the resolved equipment pool. */
private data class InitialData(
  val profile: Profile?,
  val ai: AiSettings,
  val places: List<Place>,
  val pool: List<EquipmentItemUi>,
)

/** Form state from the reducer plus loading, save outcome and the transient load failure. */
data class OnboardingVmUiState(
  val loading: Boolean = true,
  val loadError: Boolean = false,
  /** Pool items with resolved custom names; built-ins keep a null name and use UI labels. */
  val pool: List<EquipmentItemUi> = emptyList(),
  val form: OnboardingUiState = OnboardingUiState(),
  val saveError: Boolean = false,
  val dictationButton: DictationButtonState? = null,
  /** A missing model opens the shared download dialog instead of a snackbar (F11). */
  val modelDownloadDialog: Boolean = false,
  /** Progress, install or failure of a speech-model download, shown under the seed field. */
  val speechDownload: SpeechDownloadStatus? = null,
)

/**
 * Connected first-run screen: loads initial values from storage, applies reducer events, checks the
 * provider and persists the profile, inventory and AI settings (F1, F2, F14). [clock] and [zone]
 * are part of the connected-screen constructor contract; the form has no date to format today.
 * Dictation is optional: a null [dictation] means the seed field has no microphone button.
 */
class OnboardingViewModel(
  private val defaultSeed: String,
  private val profile: ProfileRepository,
  private val places: PlaceRepository,
  private val settings: SettingsRepository,
  // The default serves previews and tests; production passes the registry-backed pool.
  private val equipmentPool: EquipmentPoolRepository = PreviewPool(),
  private val checker: ConnectionChecker,
  private val clients: ChatClientProvider,
  clock: Clock,
  zone: ZoneId,
  private val dictation: Dictation? = null,
  private val speechModels: SpeechModelManager? = null,
  // The default serves previews and tests; production passes a registry-backed handle. The API key
  // is deliberately absent from it: saved state reaches task snapshots, the key stays in Keystore.
  private val savedState: SavedStateHandle = @Suppress("VisibleForTests") SavedStateHandle(),
  private val appScope: CoroutineScope = SpeechDownloads.appScope,
) : ViewModel() {

  private val mutableState = MutableStateFlow(OnboardingVmUiState())
  val state: StateFlow<OnboardingVmUiState> = mutableState.asStateFlow()

  private val placeJson = Json { encodeDefaults = true }

  private val navigation = Channel<OnboardingNavigation>(Channel.BUFFERED)
  val events: Flow<OnboardingNavigation> = navigation.receiveAsFlow()

  private val messages = Channel<OnboardingMessage>(Channel.BUFFERED)
  val messageEvents: Flow<OnboardingMessage> = messages.receiveAsFlow()

  private var checkJob: Job? = null
  private var saving = false
  private val dictationOwner = dictation?.let(::DictationOwner)
  private var dictationView: DictationView = DictationView.Free
  private var modelBusy = false
  /** The last model state, replayed after the form load replaces the initial UI state. */
  private var lastModelState: SpeechModelState? = null
  /** A failure is shown only for a download this screen started, not a stale one from storage. */
  private var downloadRequested = false
  /** One in-flight custom add: a double tap must not create two pool items. */
  private var customAddJob: Job? = null

  init {
    viewModelScope.launch { load() }
    dictationOwner?.let { owner ->
      viewModelScope.launch { owner.state.collect(::onDictationState) }
    }
    speechModels?.let { models -> viewModelScope.launch { models.state.collect(::onModelState) } }
  }

  private suspend fun load() {
    val (stored, ai, storedPlaces, poolItems) =
      try {
        val custom = equipmentPool.custom()
        val names = custom.associateBy(CustomEquipment::id, CustomEquipment::name)
        val refs = equipmentPool.all()
        InitialData(
          profile.get(),
          settings.ai.first(),
          places.observeAll().first(),
          refs.map { ref ->
            EquipmentItemUi(ref, (ref as? EquipmentRef.Custom)?.id?.let(names::get))
          },
        )
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (_: Exception) {
        mutableState.value =
          OnboardingVmUiState(loading = false, loadError = true, form = defaultForm())
        return
      }
    val defaults =
      OnboardingUiState(
        seed = stored?.seed ?: defaultSeed,
        frequency = stored?.frequencyPerWeek,
        // A fresh install has a seeded gym the user never chose: hide it and delete it on Finish,
        // so the store holds exactly the places added in the step. A returning profile keeps its
        // places, including custom items, renames and locations (F17).
        places = if (stored == null) emptyList() else storedPlaces.map { it.toDraft() },
        baseUrl = ai.baseUrl,
        model = ai.model,
      )
    val form = restoredForm(defaults)
    mutableState.value =
      OnboardingVmUiState(
        loading = false,
        pool = poolItems,
        form = form,
        speechDownload = currentSpeechDownload(),
      )
    // Write the clamped inherited draft back so a second process death cannot put an oversized
    // seed into the bundle again.
    persist(form)
    // The dictation and model flows replay before the form is ready; keep their last state.
    updateDictationButton()
  }

  private fun defaultForm() = OnboardingUiState(seed = defaultSeed)

  private fun Place.toDraft() =
    PlaceDraft(
      id = id,
      name = name,
      type = type,
      weatherMatters = weatherMatters,
      inventory = inventory,
      location = location,
      inventoryNote = inventoryNote.orEmpty(),
      // Stored values are user data: a later type change must not reset them.
      inventoryEdited = true,
      weatherTouched = true,
    )

  /**
   * Replays the user's unfinished input on top of the values read from storage. Saved values win:
   * they are newer than storage and are what the owner last saw on screen. Transient state stays at
   * its default after process death.
   */
  private fun restoredForm(defaults: OnboardingUiState): OnboardingUiState {
    // One JSON value per place: a truncated entry is dropped without losing the other drafts.
    val savedPlaces =
      savedState.get<ArrayList<String>>(KEY_PLACES)?.mapNotNull { encoded ->
        try {
          placeJson.decodeFromString<PlaceDraft>(encoded)
        } catch (_: SerializationException) {
          null
        }
      }
    val savedBaseUrl = savedState.get<String>(KEY_BASE_URL)?.limitFreeText()
    return defaults.copy(
      step =
        savedState.get<String>(KEY_STEP)?.let { name ->
          OnboardingStep.entries.firstOrNull { it.name == name }
        } ?: defaults.step,
      seed = (savedState.get<String>(KEY_SEED) ?: defaults.seed).limitFreeText(),
      // A saved null is a cleared choice, not a missing value: it must not bring the stored one
      // back.
      frequency =
        if (savedState.contains(KEY_FREQUENCY)) savedState.get<Int>(KEY_FREQUENCY)
        else defaults.frequency,
      places =
        (savedPlaces ?: defaults.places).map {
          it.copy(
            name = it.name.limitFreeText(),
            inventoryNote = it.inventoryNote.limitInventoryNote(),
          )
        },
      baseUrl = savedBaseUrl ?: defaults.baseUrl.limitFreeText(),
      // The field reason is derived, not saved: recompute it so a restored bad URL stays marked.
      baseUrlError =
        savedBaseUrl?.takeIf { it.isNotBlank() }?.let(::validateBaseUrlUi) ?: defaults.baseUrlError,
      model = (savedState.get<String>(KEY_MODEL) ?: defaults.model).limitFreeText(),
    )
  }

  /**
   * Keeps the unfinished draft across process death; the API key and transient state are excluded.
   */
  private fun persist(form: OnboardingUiState) {
    savedState[KEY_STEP] = form.step.name
    savedState[KEY_SEED] = form.seed.limitFreeText()
    savedState[KEY_FREQUENCY] = form.frequency
    savedState[KEY_PLACES] = ArrayList(form.places.map { placeJson.encodeToString(it) })
    savedState[KEY_BASE_URL] = form.baseUrl.limitFreeText()
    savedState[KEY_MODEL] = form.model.limitFreeText()
  }

  /** Repeats a failed initial read; ignored in any other state. */
  fun retryLoad() {
    if (!mutableState.value.loadError) return
    mutableState.value = OnboardingVmUiState(form = mutableState.value.form)
    viewModelScope.launch { load() }
  }

  /**
   * Applies one pure reducer event. Input before loading completes is ignored; editing an AI field
   * cancels an in-flight check so its answer cannot be applied to the changed configuration.
   */
  fun onEvent(event: OnboardingEvent) {
    if (mutableState.value.loading) return
    if (event is OnboardingEvent.CancelSpeechDownload) {
      cancelModelDownload()
      return
    }
    if (
      event is OnboardingEvent.BaseUrl ||
        event is OnboardingEvent.Model ||
        event is OnboardingEvent.ApiKey
    ) {
      checkJob?.cancel()
      checkJob = null
    }
    mutableState.update { state ->
      val form = OnboardingReducer.reduce(state.form, event)
      val clamped =
        form.copy(
          seed = form.seed.limitFreeText(),
          baseUrl = form.baseUrl.limitFreeText(),
          model = form.model.limitFreeText(),
          places =
            when (event) {
              is OnboardingEvent.PlaceName ->
                form.places.map { it.copy(name = it.name.limitFreeText()) }
              is OnboardingEvent.PlaceInventoryNote ->
                form.places.map { it.copy(inventoryNote = it.inventoryNote.limitInventoryNote()) }
              else -> form.places
            },
        )
      // The reducer derives the URL reason from the untrimmed event, so recompute it after a cap.
      val limited =
        if (clamped.baseUrl != form.baseUrl) {
          clamped.copy(baseUrlError = validateBaseUrlUi(clamped.baseUrl))
        } else {
          clamped
        }
      state.copy(form = limited, saveError = false)
    }
    persist(mutableState.value.form)
  }

  /**
   * F2: writes a typed item to the pool and selects it in [placeId] as Unverified, the same path as
   * Settings. The place itself is written only on Finish; an in-flight add ignores repeated taps.
   */
  fun addCustomEquipment(placeId: String, query: String) {
    if (mutableState.value.loading || customAddJob?.isActive == true) return
    val name = query.trim().limitFreeText()
    if (name.isBlank()) return
    customAddJob = viewModelScope.launch {
      try {
        val item = equipmentPool.add(name)
        val ref = EquipmentRef.Custom(item.id)
        mutableState.update { state ->
          state.copy(
            pool = state.pool + EquipmentItemUi(ref, item.name),
            form =
              state.form.copy(
                places =
                  state.form.places.map { place ->
                    if (place.id != placeId || ref in place.inventory) {
                      place
                    } else {
                      place.copy(
                        inventory = place.inventory + (ref to EquipmentStatus.Unverified),
                        inventoryEdited = true,
                      )
                    }
                  },
              ),
          )
        }
        persist(mutableState.value.form)
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (_: Exception) {
        mutableState.update { it.copy(saveError = true) }
      } finally {
        customAddJob = null
      }
    }
  }

  /** Sends the minimal schema-bound request; ignored unless all three AI fields are filled. */
  fun checkConnection() {
    val current = mutableState.value
    if (current.loading || current.form.saving || checkJob?.isActive == true) return
    val form = current.form
    if (!form.aiReady) return
    val config = AiConfig(form.baseUrl.trim(), form.model.trim(), form.apiKey.trim())
    mutableState.update { it.copy(form = it.form.copy(connection = ConnectionCheckUi.Checking)) }
    val job = viewModelScope.launch {
      val result =
        try {
          checker.check(clients.get(config))
        } catch (cancellation: CancellationException) {
          throw cancellation
        } catch (_: Exception) {
          // A broken client or transport is an offline failure, not an invalid answer.
          ConnectionResult.Failed(AiError.Network("connection check failed"))
        }
      val connection =
        when (result) {
          ConnectionResult.Ok -> ConnectionCheckUi.Ok
          is ConnectionResult.Failed ->
            ConnectionCheckUi.Failed(result.error.failureKind().toConnectionFailure())
        }
      mutableState.update { state ->
        val active = state.form
        val activeConfig =
          AiConfig(active.baseUrl.trim(), active.model.trim(), active.apiKey.trim())
        if (activeConfig == config) state.copy(form = active.copy(connection = connection))
        else state
      }
      if (checkJob == coroutineContext[Job]) checkJob = null
    }
    checkJob = job
  }

  /**
   * Writes the profile, inventory and optional AI settings, then reports
   * [OnboardingNavigation.Done].
   */
  fun finish() {
    val current = mutableState.value
    if (current.loading || saving) return
    val form = current.form
    // Validate before any write: a bad endpoint must not leave a saved profile and places.
    // The Coach field carries the reason, so a storage failure stays the only generic saveError.
    val savesEndpoint = form.baseUrl.isNotBlank() && form.model.isNotBlank()
    val urlError = if (savesEndpoint) validateBaseUrlUi(form.baseUrl) else null
    if (!hasRequiredForm(form) || !hasRequiredPlaces(form) || urlError != null) {
      if (urlError != null) {
        mutableState.update { it.copy(form = it.form.copy(baseUrlError = urlError)) }
      }
      return
    }
    saving = true
    mutableState.update { it.copy(form = it.form.copy(saving = true), saveError = false) }
    viewModelScope.launch { persistOnFinish(form) }
  }

  private fun hasRequiredForm(form: OnboardingUiState): Boolean {
    val frequency = form.frequency
    return form.seed.isNotBlank() && frequency != null && frequency in MIN_FREQUENCY..MAX_FREQUENCY
  }

  private fun hasRequiredPlaces(form: OnboardingUiState): Boolean =
    form.places.isNotEmpty() && form.places.all { it.name.isNotBlank() }

  private suspend fun persistOnFinish(form: OnboardingUiState) {
    try {
      profile.save(Profile(form.seed.trim(), checkNotNull(form.frequency)))
      savePlaces(form.places)
      if (form.baseUrl.isNotBlank() && form.model.isNotBlank()) {
        settings.setAiEndpoint(normalizeAiBaseUrl(form.baseUrl), form.model.trim())
      }
      if (form.apiKey.isNotBlank()) {
        settings.setApiKey(form.apiKey.trim())
      }
      settings.setOnboardingCompleted()
      navigation.send(OnboardingNavigation.Done)
      saving = false
      mutableState.update { it.copy(form = it.form.copy(saving = false)) }
    } catch (cancellation: CancellationException) {
      saving = false
      mutableState.update { it.copy(form = it.form.copy(saving = false)) }
      throw cancellation
    } catch (_: Exception) {
      saving = false
      mutableState.update { it.copy(form = it.form.copy(saving = false), saveError = true) }
    }
  }

  /**
   * Writes changed drafts first, then removes places the user deleted; the last place stays. The
   * drafts are compared with the places stored now, not with those read on load: an earlier Finish
   * may have written or deleted some of them before it failed at a later step.
   */
  private suspend fun savePlaces(drafts: List<PlaceDraft>) {
    val stored = places.observeAll().first().associateBy { it.id }
    drafts.forEach { draft ->
      val existing = stored[draft.id]
      val place = draft.asPlace(existing)
      if (existing == null || place != existing) places.upsert(place)
    }
    val kept = drafts.map { it.id }.toSet()
    stored.keys.filterNot { it in kept }.forEach { places.delete(it) }
  }

  /** Starts dictation on the first tap and stops it on the second; busy states ignore taps. */
  fun onDictate() {
    when (mutableState.value.dictationButton ?: return) {
      DictationButtonState.Idle -> dictationOwner?.start()
      DictationButtonState.Recording -> dictationOwner?.stop()
      DictationButtonState.Busy -> Unit
    }
  }

  fun onDictationPermissionDenied(permanent: Boolean = false) {
    messages.trySend(
      if (permanent) OnboardingMessage.MicrophonePermanentlyDenied
      else OnboardingMessage.Microphone,
    )
  }

  /** Confirms the shared missing-model dialog. The manager ignores a repeated download. */
  fun downloadModel() {
    val models = speechModels ?: return
    downloadRequested = true
    // The model state is a StateFlow: a retry that fails with the same reason before any progress
    // emits nothing new, so the status is refreshed here rather than only on the next emission.
    lastModelState = models.state.value
    mutableState.update {
      it.copy(modelDownloadDialog = false, speechDownload = currentSpeechDownload())
    }
    SpeechDownloads.start(models, appScope)
  }

  private fun cancelModelDownload() {
    val models = speechModels ?: return
    downloadRequested = false
    SpeechDownloads.cancel(models)
  }

  /** Declines the download: the dialog closes and no job is started. */
  fun dismissModelDownload() {
    mutableState.update { it.copy(modelDownloadDialog = false) }
  }

  /**
   * Clears the save error after the Route has shown it, so rotation does not repeat the snackbar.
   */
  fun onSaveErrorShown() {
    mutableState.update { it.copy(saveError = false) }
  }

  override fun onCleared() {
    dictationOwner?.release()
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

  /** Adds the dictated text at the end of the seed, keeping anything the user typed. */
  private fun appendRecognized(text: String) {
    val current = mutableState.value
    if (current.loading) return
    val existing = current.form.seed
    val appended = if (existing.isBlank()) text else "${existing.trimEnd()} $text"
    onEvent(OnboardingEvent.Seed(appended))
  }

  private fun reportFailure(reason: DictationFailure) {
    when (reason) {
      // The shared dialog explains the missing model; a snackbar on top of it would be redundant.
      DictationFailure.ModelMissing -> mutableState.update { it.copy(modelDownloadDialog = true) }
      DictationFailure.Microphone -> messages.trySend(OnboardingMessage.Microphone)
      DictationFailure.NoSpeech -> messages.trySend(OnboardingMessage.NoSpeech)
      DictationFailure.Recognition -> messages.trySend(OnboardingMessage.RecognitionFailed)
    }
  }

  private fun onModelState(value: SpeechModelState) {
    lastModelState = value
    modelBusy = value is SpeechModelState.Downloading || value is SpeechModelState.Installing
    // Ready ends the attempt: a later failure belongs to a new download, not to this one.
    if (value is SpeechModelState.Ready) downloadRequested = false
    val status = currentSpeechDownload()
    mutableState.update { it.copy(speechDownload = status) }
    updateDictationButton()
  }

  /**
   * The wait, progress and install states are current work and stay visible across steps. A failure
   * is shown only when this screen started the attempt, so a stale failure from an earlier session
   * does not greet the user before they try.
   */
  private fun currentSpeechDownload(): SpeechDownloadStatus? =
    when (val value = lastModelState) {
      is SpeechModelState.WaitingForConnection -> SpeechDownloadStatus.WaitingForConnection
      is SpeechModelState.Downloading ->
        SpeechDownloadStatus.Downloading(value.downloadedBytes, value.totalBytes)
      SpeechModelState.Installing -> SpeechDownloadStatus.Installing
      is SpeechModelState.Failed ->
        if (downloadRequested) {
          SpeechDownloadStatus.Failed(value.reason.toDownloadFailure())
        } else {
          null
        }
      else -> null
    }

  private fun SpeechModelFailure.toDownloadFailure(): SpeechDownloadFailure =
    when (this) {
      SpeechModelFailure.Network -> SpeechDownloadFailure.Network
      SpeechModelFailure.Checksum -> SpeechDownloadFailure.Checksum
      SpeechModelFailure.Storage -> SpeechDownloadFailure.Storage
    }

  private fun updateDictationButton() {
    if (dictationOwner == null) return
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
    mutableState.update { it.copy(dictationButton = button) }
  }
}

private fun AiFailureKind.toConnectionFailure(): ConnectionFailure =
  when (this) {
    // NotConfigured cannot reach the checker: aiReady guards both base URL, model and key.
    AiFailureKind.NotConfigured -> ConnectionFailure.Rejected
    AiFailureKind.Offline -> ConnectionFailure.Offline
    AiFailureKind.Timeout -> ConnectionFailure.Timeout
    AiFailureKind.Unauthorized -> ConnectionFailure.Unauthorized
    AiFailureKind.RateLimited -> ConnectionFailure.RateLimited
    AiFailureKind.Rejected -> ConnectionFailure.Rejected
    AiFailureKind.Server -> ConnectionFailure.Server
    AiFailureKind.InvalidAnswer -> ConnectionFailure.InvalidAnswer
    // A connection check never assembles a context, so a local catalog refusal cannot occur here.
    AiFailureKind.CatalogUnavailable -> ConnectionFailure.InvalidAnswer
  }
