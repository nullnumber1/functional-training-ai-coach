package com.nullnumber1.aifit.features.settings.vm

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nullnumber1.aifit.core.ai.client.AiConfig
import com.nullnumber1.aifit.core.ai.client.AiError
import com.nullnumber1.aifit.core.ai.geocoding.GeocodingClient
import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.ai.usecase.ChatClientProvider
import com.nullnumber1.aifit.core.ai.usecase.ConnectionChecker
import com.nullnumber1.aifit.core.ai.usecase.ConnectionResult
import com.nullnumber1.aifit.core.ai.usecase.failureKind
import com.nullnumber1.aifit.core.data.backup.BackupService
import com.nullnumber1.aifit.core.data.backup.ImportResult
import com.nullnumber1.aifit.core.data.inventory.CarriedEquipmentRepository
import com.nullnumber1.aifit.core.data.inventory.EquipmentPoolRepository
import com.nullnumber1.aifit.core.data.inventory.EquipmentRepository
import com.nullnumber1.aifit.core.data.place.PlaceRepository
import com.nullnumber1.aifit.core.data.profile.MAX_FREQUENCY
import com.nullnumber1.aifit.core.data.profile.MIN_FREQUENCY
import com.nullnumber1.aifit.core.data.profile.Profile
import com.nullnumber1.aifit.core.data.profile.ProfileRepository
import com.nullnumber1.aifit.core.data.settings.AiDefaults
import com.nullnumber1.aifit.core.data.settings.AppLocaleSource
import com.nullnumber1.aifit.core.data.settings.AppearanceSettings
import com.nullnumber1.aifit.core.data.settings.SettingsRepository
import com.nullnumber1.aifit.core.data.settings.ThemeModeSetting
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.Source
import com.nullnumber1.aifit.core.model.limitFreeText
import com.nullnumber1.aifit.core.model.suggestionsFor
import com.nullnumber1.aifit.core.speech.Dictation
import com.nullnumber1.aifit.core.speech.DictationFailure
import com.nullnumber1.aifit.core.speech.DictationOwner
import com.nullnumber1.aifit.core.speech.DictationState
import com.nullnumber1.aifit.core.speech.DictationView
import com.nullnumber1.aifit.core.speech.SpeechModelFailure
import com.nullnumber1.aifit.core.speech.SpeechModelManager
import com.nullnumber1.aifit.core.speech.SpeechModelState
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.features.settings.AppLocaleUi
import com.nullnumber1.aifit.features.settings.ConnectionFailureUi
import com.nullnumber1.aifit.features.settings.ConnectionUi
import com.nullnumber1.aifit.features.settings.EquipmentSummary
import com.nullnumber1.aifit.features.settings.PaletteUi
import com.nullnumber1.aifit.features.settings.SettingsMessage
import com.nullnumber1.aifit.features.settings.SettingsUiState
import com.nullnumber1.aifit.features.settings.SpeechFailureUi
import com.nullnumber1.aifit.features.settings.SpeechModelUi
import com.nullnumber1.aifit.features.settings.ThemeModeUi
import com.nullnumber1.aifit.features.settings.map.resolvedCameraLocale
import com.nullnumber1.aifit.features.settings.sheet.setting
import com.nullnumber1.aifit.features.settings.toAppLocaleUi
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlin.time.toJavaInstant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Unsaved values of the open sheet; the API key draft never holds a stored key. */
data class SettingsDraft(
  val baseUrl: String = "",
  val model: String = "",
  val apiKey: String = "",
  val keyVisible: Boolean = false,
  val budget: Int = AiDefaults.TOKEN_BUDGET,
  val seed: String = "",
  val baseUrlError: BaseUrlErrorUi? = null,
)

/** One-shot dictation messages the Route shows as a snackbar (F11). */
enum class SettingsDictationMessage {
  Microphone,
  /** The system will not ask for the microphone again; the message offers app settings. */
  MicrophonePermanentlyDenied,
  NoSpeech,
  RecognitionFailed,
  ModelDownloadFailed,
}

/** Immutable state of the connected settings screen (F14, F15). */
sealed interface SettingsVmUiState {
  /** Screen state plus the open sheet and the inventory needed by its equipment rows. */
  data class Ready(
    val content: SettingsUiState,
    val sheet: SettingsSheet? = null,
    val draft: SettingsDraft = SettingsDraft(),
    /** A delete waits for [SettingsEvent.DeletePlaceConfirm] before touching storage. */
    val placeDeleteConfirmation: Boolean = false,
    /** Absent when no [Dictation] was supplied: the Seed field has no trailing button. */
    val dictationButton: DictationButtonState? = null,
    val modelDownloadMb: Pair<Int, Int>? = null,
    val modelWaiting: Boolean = false,
    val speechDeleteConfirmation: Boolean = false,
    /** A missing model opens the shared download dialog instead of a snackbar (F11). */
    val modelDownloadDialog: Boolean = false,
    val placeDraft: PlaceDraft? = null,
    val pickerTarget: PickerTarget? = null,
    val query: String = "",
    val pickerSuggestions: List<EquipmentItemUi> = emptyList(),
    val pickerResults: List<EquipmentItemUi> = emptyList(),
    val pool: List<EquipmentItemUi> = emptyList(),
    val carried: Set<EquipmentRef> = emptySet(),
    /** The last place cannot be deleted (F17). */
    val canDeletePlace: Boolean = false,
    /** False while the draft is a place that has not been stored yet. */
    val placeExists: Boolean = false,
    /** Localized names of built-in items, supplied by the host for pool search. */
    val equipmentLabels: Map<EquipmentRef, String> = emptyMap(),
    /** Search state of the place editor's location field. */
    val locationSearch: LocationSearchUi = LocationSearchUi.Idle,
    val locationQuery: String = "",
    /** Initial camera of the map editor, set only while the full-screen editor is open. */
    val mapCamera: com.nullnumber1.aifit.features.settings.map.MapCamera? = null,
    /** A coarse fix that arrived after the map opened; the open editor moves its camera there. */
    val mapFollow: com.nullnumber1.aifit.features.settings.map.MapCamera? = null,
  ) : SettingsVmUiState

  /** Reading DataStore or a repository failed; retryLoad restarts the observation. */
  data object Error : SettingsVmUiState
}

/** State of the Sources sheet: the register is read on demand, not during composition. */
sealed interface SourcesUiState {
  data object Loading : SourcesUiState

  data class Ready(val sources: List<Source>) : SourcesUiState

  data object Empty : SourcesUiState

  data object Error : SourcesUiState
}

private const val DEFAULT_FREQUENCY = 2

/**
 * Connected settings screen (F14, F15). Storage is observed through four ports and one local flow;
 * every write is immediate except the six sheet drafts, which are saved only on
 * [SettingsEvent.Save]. [clock] and [zone] pin the F15 file name, so tests need no wall-clock time.
 * [appScope] outlives the screen: a model download must continue after the user leaves settings.
 */
class SettingsViewModel(
  private val settings: SettingsRepository,
  private val profile: ProfileRepository,
  private val equipment: EquipmentRepository,
  private val backup: BackupService,
  private val checker: ConnectionChecker,
  private val clients: ChatClientProvider,
  private val documents: DocumentIo,
  private val clock: Clock,
  private val zone: ZoneId,
  private val dictation: Dictation? = null,
  private val speechModels: SpeechModelManager? = null,
  private val appScope: CoroutineScope =
    CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
  speechDownloads: SpeechDownloadController? = null,
  /** The production repository delegates to LocaleManager; tests pass a fake source here. */
  private val appLocales: AppLocaleSource = settings,
  private val places: PlaceRepository,
  private val pool: EquipmentPoolRepository,
  private val carried: CarriedEquipmentRepository,
  /** The host injects the app-scoped client; tests pass a fake, never a real service. */
  private val geocoder: GeocodingClient? = null,
  // Reason: the default is for previews and tests; the host passes a handle that is restored.
  savedState: SavedStateHandle = @Suppress("VisibleForTests") SavedStateHandle(),
) : ViewModel() {
  private val newPlace = NewPlaceDraft(savedState)

  /** One owner for the download job: the app graph's singleton, or a local one without a graph. */
  private val downloads: SpeechDownloadController? =
    speechDownloads ?: speechModels?.let { SpeechDownloadController(it, appScope) }

  private val local =
    MutableStateFlow(
      LocalSettings(
        // The picker and the map of a new place are not restored, only the sheet below them.
        sheet = if (newPlace.restored == null) null else SettingsSheet.Place,
        dictationButton = if (dictation == null) null else DictationButtonState.Idle,
      ),
    )
  private val speech: Flow<SpeechModelUi?> = speechModels?.state?.map { it.toUi() } ?: flowOf(null)

  /** All place drafts and writes live here; the screen only observes its flows. */
  private val placesController =
    PlacesController(
      places = places,
      pool = pool,
      carried = carried,
      content = { currentContent() },
      write = { block -> write(block) },
      closeSheet = { closeSheet() },
      showSheet = { sheet -> local.update { it.copy(sheet = sheet) } },
      geocoder = geocoder ?: UnavailableGeocoder,
      scope = viewModelScope,
      language = {
        val resolved = appLocales.resolvedLocales.value.firstOrNull() ?: Locale.getDefault()
        if (resolved.language.lowercase(Locale.ROOT) == "ru") "ru" else "en"
      },
      cameraLocale = {
        resolvedCameraLocale(appLocales.resolvedLocales.value, appLocales.deviceLocales)
      },
      newPlace = newPlace,
    )

  private fun currentContent(): SettingsUiState =
    (state.value as? SettingsVmUiState.Ready)?.content ?: initialState().content

  private val retryRead = MutableStateFlow(0)
  private val mutableSources = MutableStateFlow<SourcesUiState>(SourcesUiState.Loading)

  /** Attribution register for the Sources sheet, read on demand. */
  val sources: StateFlow<SourcesUiState> = mutableSources.asStateFlow()

  /** Reads the register off the composition thread; failures become an explicit sheet state. */
  private fun loadSources() {
    viewModelScope.launch {
      mutableSources.value = SourcesUiState.Loading
      mutableSources.value =
        settings
          .sources()
          .fold(
            onSuccess = { list ->
              if (list.isEmpty()) SourcesUiState.Empty else SourcesUiState.Ready(list)
            },
            onFailure = { SourcesUiState.Error },
          )
    }
  }

  private val dictationMessages = Channel<SettingsDictationMessage>(Channel.BUFFERED)
  val dictationMessageEvents: Flow<SettingsDictationMessage> = dictationMessages.receiveAsFlow()

  /** A missing model can only be downloaded when a manager was supplied. */
  val canDownloadModel: Boolean
    get() = speechModels != null

  /** Our claim on the shared microphone: foreign results and commands are never ours. */
  private val dictationOwner = dictation?.let(::DictationOwner)
  private var dictationView: DictationView = DictationView.Free
  private var modelBusy = false
  private var downloadRequested = false

  init {
    dictationOwner?.let { owner ->
      viewModelScope.launch { owner.state.collect(::onDictationState) }
    }
    speechModels?.let { models -> viewModelScope.launch { models.state.collect(::onModelState) } }
  }

  val state: StateFlow<SettingsVmUiState> =
    retryRead
      .flatMapLatest {
        combine(settings.ai, settings.appearance, profile.observe(), equipment.observe(), local) {
            ai,
            appearance,
            stored,
            inventory,
            current ->
            SettingsVmUiState.Ready(
              content =
                SettingsUiState(
                  baseUrl = ai.baseUrl,
                  model = ai.model,
                  hasKey = ai.hasKey,
                  tokenBudget = ai.tokenBudget,
                  connection = current.connection,
                  seedPreview = stored?.seed.orEmpty(),
                  frequency = stored?.frequencyPerWeek,
                  equipmentSummary = inventory.summary(),
                  themeMode = appearance.mode.toUi(),
                  pureBlack = appearance.pureBlack,
                  dynamicColor = appearance.dynamicColor,
                  palette =
                    if (appearance.dynamicColor) PaletteUi.Dynamic
                    else PaletteUi.valueOf(appearance.palette.name),
                  busy = current.busy,
                  message = current.message,
                  importConfirmationUri = current.importConfirmationUri,
                ),
              sheet = current.sheet,
              draft = current.draft,
              dictationButton = current.dictationButton,
              modelDownloadMb = current.modelDownloadMb,
              modelWaiting = current.modelWaiting,
              speechDeleteConfirmation = current.speechDeleteConfirmation,
              modelDownloadDialog = current.modelDownloadDialog,
            )
          }
          .combine(appLocales.appLocales) { ready, locales ->
            ready.copy(content = ready.content.copy(appLocale = locales.toAppLocaleUi()))
          }
          .combine(speech) { ready, model ->
            if (model == null) ready else ready.copy(content = ready.content.copy(speech = model))
          }
          .combine(placesController.placeRows) { ready, rows -> ready.withPlaces(rows) }
          .combine(placesController.carriedRows) { ready, refs -> ready.withCarried(refs) }
          .combine(placesController.poolRows) { ready, items -> ready.copy(pool = items) }
          .combine(placesController.draft) { ready, draft -> ready.withDraft(draft) }
          .combine(placesController.deleteConfirmation) { ready, confirm ->
            ready.copy(placeDeleteConfirmation = confirm)
          }
          .combine(placesController.target) { ready, target -> ready.copy(pickerTarget = target) }
          .combine(placesController.labelRows) { ready, labels ->
            ready.copy(equipmentLabels = labels).withQuery(ready.query)
          }
          .combine(placesController.query) { ready, value -> ready.withQuery(value) }
          .combine(placesController.locationQuery) { ready, value ->
            ready.copy(locationQuery = value)
          }
          .combine(placesController.locationSearch) { ready, value ->
            ready.copy(locationSearch = value)
          }
          .combine(placesController.mapCamera) { ready, value -> ready.copy(mapCamera = value) }
          .combine(placesController.mapFollow) { ready, value -> ready.copy(mapFollow = value) }
          .map<SettingsVmUiState.Ready, SettingsVmUiState> { it }
          .catch { failure ->
            if (failure is CancellationException) throw failure
            emit(SettingsVmUiState.Error)
          }
      }
      // Eagerly keeps the observation alive for synchronous state reads; the Route is the only
      // host.
      .stateIn(viewModelScope, SharingStarted.Eagerly, initialState())

  /** Resubscribes to every observed repository after a failed read. */
  fun retryLoad() {
    retryRead.update { it + 1 }
  }

  private var checkJob: Job? = null

  fun onEvent(event: SettingsEvent) {
    when (event) {
      is SettingsEvent.Open -> openSheet(event.sheet)
      SettingsEvent.Dismiss -> closeSheet()
      SettingsEvent.LoadSources -> loadSources()
      is SettingsEvent.BaseUrl ->
        local.update {
          it.copy(
            draft =
              it.draft.copy(baseUrl = event.value, baseUrlError = validateBaseUrlUi(event.value)),
          )
        }
      is SettingsEvent.Model -> local.update { it.copy(draft = it.draft.copy(model = event.value)) }
      is SettingsEvent.Key -> local.update { it.copy(draft = it.draft.copy(apiKey = event.value)) }
      SettingsEvent.ToggleKey ->
        local.update { it.copy(draft = it.draft.copy(keyVisible = !it.draft.keyVisible)) }
      is SettingsEvent.Budget ->
        local.update { it.copy(draft = it.draft.copy(budget = event.value)) }
      is SettingsEvent.Seed ->
        local.update { it.copy(draft = it.draft.copy(seed = event.value.limitFreeText())) }
      SettingsEvent.Save -> saveSheet()
      SettingsEvent.ClearKey -> clearKey()
      else -> onSettingEvent(event)
    }
  }

  /** Immediate settings writes: no draft, no save step. */
  private fun onSettingEvent(event: SettingsEvent) {
    if (onImportEvent(event)) return
    if (onSpeechEvent(event)) return
    when (event) {
      is SettingsEvent.Frequency -> setFrequency(event.value)
      is SettingsEvent.Theme -> setTheme(event.mode)
      is SettingsEvent.PureBlack -> setAppearance { it.copy(pureBlack = event.value) }
      is SettingsEvent.DynamicColor -> setAppearance { it.copy(dynamicColor = event.value) }
      is SettingsEvent.Palette -> setPalette(event.value)
      is SettingsEvent.Language -> setLanguage(event.value)
      else -> placesController.handle(event)
    }
  }

  private fun setLanguage(value: AppLocaleUi) = write { appLocales.setAppLocales(value.locales()) }

  /** Speech events never touch drafts: a download or a delete is independent of any sheet. */
  private fun onSpeechEvent(event: SettingsEvent): Boolean =
    when (event) {
      SettingsEvent.SpeechDownload -> {
        downloadModel()
        true
      }
      SettingsEvent.SpeechCancel -> {
        downloads?.cancel()
        true
      }
      SettingsEvent.SpeechDownloadDismiss -> {
        dismissModelDownload()
        true
      }
      SettingsEvent.SpeechDelete -> {
        local.update { it.copy(speechDeleteConfirmation = true) }
        true
      }
      SettingsEvent.SpeechDeleteConfirm -> {
        confirmSpeechDelete()
        true
      }
      SettingsEvent.SpeechDeleteDismiss -> {
        local.update { it.copy(speechDeleteConfirmation = false) }
        true
      }
      else -> false
    }

  /** Import confirmation is separate: no branch here may read the file or replace data early. */
  private fun onImportEvent(event: SettingsEvent): Boolean =
    when (event) {
      is SettingsEvent.ImportSelected -> {
        local.update { it.copy(importConfirmationUri = event.uri) }
        true
      }
      SettingsEvent.ImportDismiss -> {
        local.update { it.copy(importConfirmationUri = null) }
        true
      }
      SettingsEvent.ImportConfirm -> {
        confirmImport()
        true
      }
      else -> false
    }

  /**
   * Only the confirmation event reaches storage. The Uri is captured before the state is cleared,
   * so a second confirm cannot read the file or replace the data twice.
   */
  private fun confirmImport() {
    val uri = local.value.importConfirmationUri ?: return
    local.update { it.copy(importConfirmationUri = null) }
    import(uri)
  }

  /** Toggles dictation in the Seed field; absent without a [Dictation] or while busy. */
  fun onDictate() {
    when ((state.value as? SettingsVmUiState.Ready)?.dictationButton ?: return) {
      DictationButtonState.Idle -> dictationOwner?.start()
      DictationButtonState.Recording -> dictationOwner?.stop()
      DictationButtonState.Busy -> Unit
    }
  }

  fun onDictationPermissionDenied(permanent: Boolean = false) {
    if (local.value.sheet != SettingsSheet.Seed) return
    dictationMessages.trySend(
      if (permanent) SettingsDictationMessage.MicrophonePermanentlyDenied
      else SettingsDictationMessage.Microphone,
    )
  }

  /** Confirms a download from the missing-model dialog or the Seed sheet retry. */
  fun downloadModel() {
    val models = downloads ?: return
    downloadRequested = true
    local.update { it.copy(modelDownloadDialog = false) }
    models.start()
  }

  /** Declines the download: the dialog closes and no job is started. */
  fun dismissModelDownload() {
    local.update { it.copy(modelDownloadDialog = false) }
  }

  override fun onCleared() {
    dictationOwner?.release()
  }

  private fun onDictationState(view: DictationView) {
    dictationView = view
    when (view) {
      is DictationView.Own -> {
        when (val state = view.state) {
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
      else -> updateDictationButton()
    }
  }

  /** Every way of closing a sheet stops our dictation; a foreign recording keeps running. */
  private fun closeSheet(resetConnection: Boolean = false) {
    dictationOwner?.release()
    placesController.reset()
    local.update {
      if (resetConnection) {
        it.copy(
          sheet = null,
          draft = SettingsDraft(),
          connection = ConnectionUi.Idle,
          speechDeleteConfirmation = false,
          modelDownloadDialog = false,
        )
      } else {
        it.copy(
          sheet = null,
          draft = SettingsDraft(),
          speechDeleteConfirmation = false,
          modelDownloadDialog = false,
        )
      }
    }
  }

  /** Dictation only ever adds text: the words already in the Seed field are kept. */
  private fun appendRecognized(text: String) {
    if (local.value.sheet != SettingsSheet.Seed) return
    local.update { current ->
      val existing = current.draft.seed
      val appended = if (existing.isBlank()) text else "${existing.trimEnd()} $text"
      current.copy(draft = current.draft.copy(seed = appended.limitFreeText()))
    }
  }

  private fun reportFailure(reason: DictationFailure) {
    if (local.value.sheet != SettingsSheet.Seed) return
    when (reason) {
      // The shared dialog explains the missing model; a snackbar on top of it would be redundant.
      DictationFailure.ModelMissing -> local.update { it.copy(modelDownloadDialog = true) }
      DictationFailure.Microphone -> dictationMessages.trySend(SettingsDictationMessage.Microphone)
      DictationFailure.NoSpeech -> dictationMessages.trySend(SettingsDictationMessage.NoSpeech)
      DictationFailure.Recognition ->
        dictationMessages.trySend(SettingsDictationMessage.RecognitionFailed)
    }
  }

  private fun onModelState(value: SpeechModelState) {
    modelBusy = value is SpeechModelState.Downloading || value is SpeechModelState.Installing
    val progress =
      if (value is SpeechModelState.Downloading) {
        value.downloadedBytes.toMb() to value.totalBytes.toMb()
      } else {
        null
      }
    local.update {
      it.copy(
        modelDownloadMb = progress,
        modelWaiting = value is SpeechModelState.WaitingForConnection,
      )
    }
    updateDictationButton()
    // A StateFlow replays its last value; only a failure of our own download is worth reporting.
    if (value is SpeechModelState.Failed && downloadRequested) {
      downloadRequested = false
      if (local.value.sheet == SettingsSheet.Seed) {
        dictationMessages.trySend(SettingsDictationMessage.ModelDownloadFailed)
      }
    }
  }

  private fun updateDictationButton() {
    local.update { current ->
      if (current.dictationButton == null) {
        current
      } else {
        val button =
          when {
            modelBusy -> DictationButtonState.Busy
            else ->
              when (val view = dictationView) {
                DictationView.Foreign -> DictationButtonState.Busy
                DictationView.Free -> DictationButtonState.Idle
                is DictationView.Own ->
                  when (view.state) {
                    is DictationState.Recording -> DictationButtonState.Recording
                    is DictationState.Recognizing -> DictationButtonState.Busy
                    else -> DictationButtonState.Idle
                  }
              }
          }
        current.copy(dictationButton = button)
      }
    }
  }

  private fun Long.toMb(): Int = (this / BYTES_PER_MB).roundToInt()

  /** Sends the same schema-bound ping as onboarding, using only stored AI settings and key. */
  fun checkConnection() {
    if (checkJob?.isActive == true) return
    val job = viewModelScope.launch {
      try {
        val key = settings.apiKey()
        val ai = settings.ai.first()
        when {
          key.isNullOrBlank() -> notConfigured()
          ai.baseUrl.isBlank() || ai.model.isBlank() -> notConfigured()
          else -> {
            val config = AiConfig(ai.baseUrl.trim(), ai.model.trim(), key.trim())
            local.update { it.copy(busy = true, connection = ConnectionUi.Checking) }
            val result =
              try {
                checker.check(clients.get(config))
              } catch (cancellation: CancellationException) {
                throw cancellation
              } catch (_: Exception) {
                // A broken client or transport is an offline failure, not an invalid answer.
                ConnectionResult.Failed(AiError.Network("connection check failed"))
              }
            // A key or endpoint changed while the provider was answering is a stale result.
            val currentAi = settings.ai.first()
            val currentKey = settings.apiKey()
            val current =
              if (currentKey.isNullOrBlank()) {
                null
              } else {
                AiConfig(currentAi.baseUrl.trim(), currentAi.model.trim(), currentKey.trim())
              }
            local.update {
              if (current == config) it.copy(connection = result.toUi())
              else it.copy(connection = ConnectionUi.Idle)
            }
          }
        }
      } finally {
        local.update { it.copy(busy = false) }
        if (checkJob == coroutineContext[Job]) checkJob = null
      }
    }
    checkJob = job
  }

  /** The dialog's confirm event is the only path that reaches storage. */
  private fun confirmSpeechDelete() {
    local.update { it.copy(speechDeleteConfirmation = false) }
    val models = speechModels ?: return
    downloads?.cancel()
    appScope.launch { models.delete() }
  }

  /** `aifit-backup-<yyyy-MM-dd>.json`, dated in the configured zone (F15). */
  fun exportFileName(): String {
    val date = clock.now().toJavaInstant().atZone(zone).toLocalDate()
    return "aifit-backup-${DateTimeFormatter.ISO_LOCAL_DATE.format(date)}.json"
  }

  fun export(uri: String) =
    writeResult(SettingsMessage.ExportFailed) {
      documents.write(uri, backup.export())
      SettingsMessage.Exported
    }

  /** No public entry point: only [SettingsEvent.ImportConfirm] may replace the stored data. */
  private fun import(uri: String) =
    writeResult(SettingsMessage.ImportInvalid) {
      val text =
        try {
          documents.read(uri)
        } catch (_: ImportDocumentTooLargeException) {
          return@writeResult SettingsMessage.ImportTooLarge
        }
      when (backup.import(text)) {
        is ImportResult.Imported -> SettingsMessage.Imported
        is ImportResult.UnsupportedVersion -> SettingsMessage.ImportUnsupportedVersion
        is ImportResult.ActiveWorkout -> SettingsMessage.ImportActiveWorkout
        is ImportResult.Invalid -> SettingsMessage.ImportInvalid
      }
    }

  /** Clears the one-shot snackbar message after the screen has shown it. */
  fun onMessageShown() = local.update { it.copy(message = null) }

  private fun openSheet(sheet: SettingsSheet) {
    val content = (state.value as? SettingsVmUiState.Ready)?.content ?: return
    local.update {
      it.copy(
        sheet = sheet,
        draft =
          when (sheet) {
            SettingsSheet.BaseUrl -> SettingsDraft(baseUrl = content.baseUrl)
            SettingsSheet.Model -> SettingsDraft(model = content.model)
            SettingsSheet.Key -> SettingsDraft()
            SettingsSheet.Budget -> SettingsDraft(budget = content.tokenBudget)
            SettingsSheet.Seed -> SettingsDraft(seed = content.seedPreview.limitFreeText())
            SettingsSheet.Place -> SettingsDraft()
            SettingsSheet.Map -> SettingsDraft()
            SettingsSheet.EquipmentPicker -> SettingsDraft()
            SettingsSheet.Palette -> SettingsDraft()
            SettingsSheet.Sources -> SettingsDraft()
          },
      )
    }
  }

  /** An incomplete or invalid draft keeps its sheet open: nothing was written to storage. */
  private fun canSave(
    sheet: SettingsSheet,
    draft: SettingsDraft,
    content: SettingsUiState,
  ): Boolean =
    when (sheet) {
      SettingsSheet.BaseUrl ->
        validateBaseUrlUi(draft.baseUrl) == null && content.model.isNotBlank()
      SettingsSheet.Model -> content.baseUrl.isNotBlank() && draft.model.isNotBlank()
      SettingsSheet.Key -> draft.apiKey.isNotBlank()
      SettingsSheet.Budget -> true
      SettingsSheet.Seed -> draft.seed.isNotBlank()
      SettingsSheet.Place -> false
      SettingsSheet.Map -> false
      SettingsSheet.EquipmentPicker -> false
      SettingsSheet.Palette -> false
      SettingsSheet.Sources -> false
    }

  private fun saveSheet() {
    val sheet = local.value.sheet ?: return
    val draft = local.value.draft
    val content = (state.value as? SettingsVmUiState.Ready)?.content
    if (content == null || !canSave(sheet, draft, content)) return
    checkJob?.cancel()
    write {
      when (sheet) {
        SettingsSheet.BaseUrl -> settings.setAiEndpoint(draft.baseUrl.trim(), content.model.trim())
        SettingsSheet.Model -> settings.setAiEndpoint(content.baseUrl.trim(), draft.model.trim())
        SettingsSheet.Key -> settings.setApiKey(draft.apiKey.trim())
        SettingsSheet.Budget -> settings.setTokenBudget(draft.budget)
        SettingsSheet.Seed -> saveProfile(draft.seed.trim(), content.frequency ?: DEFAULT_FREQUENCY)
        else -> Unit
      }
      closeSheet(resetConnection = true)
    }
  }

  private fun clearKey() {
    // Clearing the key changes the AI configuration: a ping already in flight must not land.
    checkJob?.cancel()
    write {
      settings.clearApiKey()
      closeSheet(resetConnection = true)
    }
  }

  private fun setFrequency(value: Int) {
    val seed = (state.value as? SettingsVmUiState.Ready)?.content?.seedPreview?.trim().orEmpty()
    if (value !in MIN_FREQUENCY..MAX_FREQUENCY || seed.isEmpty()) return
    write { saveProfile(seed, value) }
  }

  private suspend fun saveProfile(seed: String, frequency: Int) {
    if (seed.isNotBlank()) profile.save(Profile(seed, frequency))
  }

  private fun setTheme(mode: ThemeModeUi) = setAppearance { it.copy(mode = mode.toSetting()) }

  private fun setAppearance(change: (AppearanceSettings) -> AppearanceSettings) = write {
    settings.setAppearance(change(settings.appearance.first()))
  }

  /** Dynamic means wallpaper colors; choosing a seed palette turns it off again. */
  private fun setPalette(value: PaletteUi) {
    val setting = value.setting()
    if (setting == null) {
      setAppearance { it.copy(dynamicColor = true) }
    } else {
      setAppearance { it.copy(palette = setting, dynamicColor = false) }
    }
  }

  private fun notConfigured() = local.update {
    it.copy(connection = ConnectionUi.Failed(ConnectionFailureUi.NotConfigured))
  }

  private fun write(block: suspend () -> Unit) {
    viewModelScope.launch {
      try {
        block()
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (_: Exception) {
        // A failed write leaves the sheet open with its draft; no data is silently discarded.
        local.update { it.copy(message = SettingsMessage.SaveFailed) }
      }
    }
  }

  private fun writeResult(failure: SettingsMessage, block: suspend () -> SettingsMessage) {
    viewModelScope.launch {
      local.update { it.copy(busy = true, message = null) }
      try {
        val message = block()
        local.update { it.copy(message = message) }
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (_: Exception) {
        local.update { it.copy(message = failure) }
      } finally {
        local.update { it.copy(busy = false) }
      }
    }
  }

  private data class LocalSettings(
    val connection: ConnectionUi = ConnectionUi.Idle,
    val busy: Boolean = false,
    val message: SettingsMessage? = null,
    val sheet: SettingsSheet? = null,
    val draft: SettingsDraft = SettingsDraft(),
    val dictationButton: DictationButtonState? = null,
    val modelDownloadMb: Pair<Int, Int>? = null,
    val modelWaiting: Boolean = false,
    val speechDeleteConfirmation: Boolean = false,
    val modelDownloadDialog: Boolean = false,
    /** Owned by the ViewModel, so the pending confirmation survives rotation. */
    val importConfirmationUri: String? = null,
  )

  private companion object {
    const val BYTES_PER_MB = 1_000_000.0

    fun initialState() =
      SettingsVmUiState.Ready(
        content =
          SettingsUiState(
            baseUrl = "",
            model = "",
            hasKey = false,
            tokenBudget = AiDefaults.TOKEN_BUDGET,
            connection = ConnectionUi.Idle,
            seedPreview = "",
            frequency = null,
            equipmentSummary = EquipmentSummary(0, 0, 0),
            themeMode = ThemeModeUi.System,
            appLocale = AppLocaleUi.System,
            pureBlack = false,
            dynamicColor = false,
            palette = PaletteUi.Classic,
            busy = false,
            message = null,
          ),
      )
  }
}

private fun SettingsVmUiState.Ready.withPlaces(rows: List<Place>): SettingsVmUiState.Ready {
  val exists = placeDraft?.id?.let { id -> rows.any { it.id == id } } == true
  return copy(
    content = content.copy(places = rows),
    canDeletePlace = exists && rows.size > 1,
    placeExists = exists,
  )
}

private fun SettingsVmUiState.Ready.withDraft(draft: PlaceDraft?): SettingsVmUiState.Ready {
  val exists = draft?.id?.let { id -> content.places.any { it.id == id } } == true
  return copy(
    placeDraft = draft,
    canDeletePlace = exists && content.places.size > 1,
    placeExists = exists,
  )
}

private fun SettingsVmUiState.Ready.withCarried(refs: Set<EquipmentRef>): SettingsVmUiState.Ready =
  copy(content = content.copy(carriedCount = refs.size), carried = refs)

private fun SettingsVmUiState.Ready.withQuery(value: String): SettingsVmUiState.Ready {
  val updated = copy(query = value)
  val target = updated.pickerTarget ?: return updated
  val taken = updated.takenRefs(target)
  return updated.copy(
    pickerSuggestions = updated.suggestions(updated.suggestedRefs(target), taken),
    pickerResults = updated.results(),
  )
}

private fun SettingsVmUiState.Ready.takenRefs(target: PickerTarget): Set<EquipmentRef> =
  when (target) {
    is PickerTarget.Place ->
      placeDraft?.inventory?.keys
        ?: content.places.firstOrNull { it.id == target.id }?.inventory?.keys
        ?: emptySet()
    PickerTarget.Carried -> emptySet()
  }

private fun SettingsVmUiState.Ready.suggestedRefs(target: PickerTarget): List<EquipmentRef> =
  when (target) {
    is PickerTarget.Place -> {
      val type =
        content.places.firstOrNull { it.id == target.id }?.type ?: placeDraft?.type ?: PlaceType.Gym
      suggestionsFor(type)
    }
    PickerTarget.Carried -> carriedSuggestions
  }

private fun SettingsVmUiState.Ready.suggestions(
  refs: List<EquipmentRef>,
  taken: Set<EquipmentRef>,
): List<EquipmentItemUi> =
  refs.filterNot(taken::contains).map { ref ->
    pool.firstOrNull { it.ref == ref } ?: EquipmentItemUi(ref)
  }

private fun SettingsVmUiState.Ready.results(): List<EquipmentItemUi> {
  val value = query.trim()
  if (value.isEmpty()) return emptyList()
  return pool.filter { item ->
    val label = equipmentLabels[item.ref] ?: item.customName ?: item.ref.asText()
    item.matches(value, label)
  }
}

private fun Map<Equipment, EquipmentStatus>.summary(): EquipmentSummary {
  var available = 0
  var missing = 0
  var unverified = 0
  values.forEach { status ->
    when (status) {
      EquipmentStatus.Available -> available++
      EquipmentStatus.Missing -> missing++
      EquipmentStatus.Unverified -> unverified++
    }
  }
  return EquipmentSummary(available, missing, unverified)
}

private fun ConnectionResult.toUi(): ConnectionUi =
  when (this) {
    ConnectionResult.Ok -> ConnectionUi.Ok
    is ConnectionResult.Failed -> ConnectionUi.Failed(error.failureKind().toUi())
  }

private fun AiFailureKind.toUi(): ConnectionFailureUi =
  when (this) {
    AiFailureKind.NotConfigured -> ConnectionFailureUi.NotConfigured
    AiFailureKind.Offline -> ConnectionFailureUi.Offline
    AiFailureKind.Timeout -> ConnectionFailureUi.Timeout
    AiFailureKind.Unauthorized -> ConnectionFailureUi.Unauthorized
    AiFailureKind.RateLimited -> ConnectionFailureUi.RateLimited
    AiFailureKind.Rejected -> ConnectionFailureUi.Rejected
    AiFailureKind.Server -> ConnectionFailureUi.Server
    AiFailureKind.InvalidAnswer -> ConnectionFailureUi.InvalidAnswer
    // A connection check never assembles a context, so a local catalog refusal cannot occur here.
    AiFailureKind.CatalogUnavailable -> ConnectionFailureUi.InvalidAnswer
  }

private fun SpeechModelState.toUi(): SpeechModelUi =
  when (this) {
    is SpeechModelState.NotInstalled -> SpeechModelUi.NotInstalled(downloadBytes)
    is SpeechModelState.WaitingForConnection -> SpeechModelUi.WaitingForConnection
    is SpeechModelState.Downloading -> SpeechModelUi.Downloading(downloadedBytes, totalBytes)
    SpeechModelState.Installing -> SpeechModelUi.Installing
    is SpeechModelState.Ready -> SpeechModelUi.Ready(diskBytes)
    is SpeechModelState.Failed -> SpeechModelUi.Failed(reason.toUi(), downloadBytes, bytesToFree)
  }

private fun SpeechModelFailure.toUi(): SpeechFailureUi =
  when (this) {
    SpeechModelFailure.Network -> SpeechFailureUi.Network
    SpeechModelFailure.Checksum -> SpeechFailureUi.Checksum
    SpeechModelFailure.Storage -> SpeechFailureUi.Storage
  }

private fun ThemeModeSetting.toUi(): ThemeModeUi =
  when (this) {
    ThemeModeSetting.System -> ThemeModeUi.System
    ThemeModeSetting.Light -> ThemeModeUi.Light
    ThemeModeSetting.Dark -> ThemeModeUi.Dark
  }

private fun ThemeModeUi.toSetting(): ThemeModeSetting =
  when (this) {
    ThemeModeUi.System -> ThemeModeSetting.System
    ThemeModeUi.Light -> ThemeModeSetting.Light
    ThemeModeUi.Dark -> ThemeModeSetting.Dark
  }
