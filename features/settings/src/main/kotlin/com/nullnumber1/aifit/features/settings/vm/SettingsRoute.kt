package com.nullnumber1.aifit.features.settings.vm

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nullnumber1.aifit.core.ai.client.AiConfig
import com.nullnumber1.aifit.core.ai.client.AiResult
import com.nullnumber1.aifit.core.ai.client.ChatClient
import com.nullnumber1.aifit.core.ai.client.ChatCompletion
import com.nullnumber1.aifit.core.ai.client.ChatMessage
import com.nullnumber1.aifit.core.ai.usecase.ChatClientProvider
import com.nullnumber1.aifit.core.ai.usecase.ConnectionChecker
import com.nullnumber1.aifit.core.ai.usecase.ConnectionResult
import com.nullnumber1.aifit.core.data.backup.BackupService
import com.nullnumber1.aifit.core.data.backup.ImportResult
import com.nullnumber1.aifit.core.data.inventory.DefaultInventory
import com.nullnumber1.aifit.core.data.inventory.EquipmentRepository
import com.nullnumber1.aifit.core.data.location.AndroidCurrentLocationSource
import com.nullnumber1.aifit.core.data.location.CurrentLocationSource
import com.nullnumber1.aifit.core.data.profile.Profile
import com.nullnumber1.aifit.core.data.profile.ProfileRepository
import com.nullnumber1.aifit.core.data.settings.AiSettings
import com.nullnumber1.aifit.core.data.settings.AppearanceSettings
import com.nullnumber1.aifit.core.data.settings.SettingsRepository
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.speech.SpeechModel
import com.nullnumber1.aifit.core.ui.component.ErrorState
import com.nullnumber1.aifit.core.ui.component.SpeechModelDownloadDialog
import com.nullnumber1.aifit.core.ui.component.TonalBackground
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.core.ui.permission.dispatchDictationPermission
import com.nullnumber1.aifit.core.ui.permission.rememberDictationPermissionRequest
import com.nullnumber1.aifit.core.ui.permission.rememberNotificationPermissionThen
import com.nullnumber1.aifit.core.ui.place.placeDisplayName
import com.nullnumber1.aifit.features.settings.R
import com.nullnumber1.aifit.features.settings.SettingsContent
import com.nullnumber1.aifit.features.settings.ThemeModeUi
import com.nullnumber1.aifit.features.settings.map.MapEditor
import com.nullnumber1.aifit.features.settings.map.MapHostFactory
import com.nullnumber1.aifit.features.settings.map.MapLibreMapHostFactory
import com.nullnumber1.aifit.features.settings.map.mapPalette
import com.nullnumber1.aifit.features.settings.sheet.ApiKeySheet
import com.nullnumber1.aifit.features.settings.sheet.EquipmentPickerSheet
import com.nullnumber1.aifit.features.settings.sheet.PaletteSheet
import com.nullnumber1.aifit.features.settings.sheet.PlaceSheet
import com.nullnumber1.aifit.features.settings.sheet.SeedSheet
import com.nullnumber1.aifit.features.settings.sheet.SourcesSheet
import com.nullnumber1.aifit.features.settings.sheet.TextValueSheet
import com.nullnumber1.aifit.features.settings.sheet.TokenBudgetSheet
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.JsonObject

/**
 * Connected settings screen: the ViewModel owns drafts and writes, the Route owns the SAF pickers.
 * A cancelled picker delivers `null` and leaves the state untouched.
 */
@Composable
fun SettingsRoute(
  viewModel: SettingsViewModel,
  modifier: Modifier = Modifier,
  /** A fixed coarse point for previews and tests; production reads the device once on tap. */
  currentLocation: CurrentLocationSource? = null,
  /** Synthetic in tests, so native MapLibre is never loaded by Robolectric or screenshots. */
  mapHostFactory: MapHostFactory = MapLibreMapHostFactory,
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  // The system may kill a stopped app without another callback.
  LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onEvent(SettingsEvent.AppStopped) }
  val resources = LocalResources.current
  val context = LocalContext.current
  val androidLocation =
    remember(context) { AndroidCurrentLocationSource(context.applicationContext) }
  val location = currentLocation ?: androidLocation
  val locationLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        viewModel.onEvent(SettingsEvent.CurrentLocation(location))
      } else {
        viewModel.onEvent(SettingsEvent.LocationPermissionDenied)
      }
    }
  val handleEvent: (SettingsEvent) -> Unit = { event ->
    when (event) {
      SettingsEvent.UseCurrentLocation -> {
        val loading =
          (viewModel.state.value as? SettingsVmUiState.Ready)?.locationSearch ==
            LocationSearchUi.CurrentLocationLoading
        if (!loading) {
          if (
            context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
              PackageManager.PERMISSION_GRANTED
          ) {
            viewModel.onEvent(SettingsEvent.CurrentLocation(location))
          } else {
            // The permission is requested only by this tap, never at startup or in the background.
            locationLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
          }
        }
      }
      SettingsEvent.TurnOnLocation ->
        context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
      is SettingsEvent.OpenMap -> {
        val granted =
          context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        // The map never asks for permission; without it the locale centroid is the fallback.
        viewModel.onEvent(event.copy(source = if (granted) location else null))
      }
      else -> viewModel.onEvent(event)
    }
  }
  LaunchedEffect(Unit) {
    viewModel.onEvent(
      SettingsEvent.EquipmentLabels(
        Equipment.entries
          .filter { it != Equipment.Bodyweight }
          .associate { EquipmentRef.BuiltIn(it) to resources.getString(it.labelRes()) },
      ),
    )
  }
  val dictate =
    rememberDictateAction(
      viewModel::onDictate,
      { viewModel.onDictationPermissionDenied() },
      { viewModel.onDictationPermissionDenied(permanent = true) },
    )
  val requestDownloadModel = rememberNotificationPermissionThen {
    viewModel.onEvent(SettingsEvent.SpeechDownload)
  }
  val export =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(JSON_MIME)) { uri ->
      if (uri != null) viewModel.export(uri.toString())
    }
  val import =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) viewModel.onEvent(SettingsEvent.ImportSelected(uri.toString()))
    }
  if (state is SettingsVmUiState.Error) {
    TonalBackground(modifier = modifier.fillMaxSize()) {
      ErrorState(
        title = stringResource(R.string.settings_read_error_title),
        body = stringResource(R.string.settings_read_error_body),
        onRetry = viewModel::retryLoad,
        modifier =
          Modifier.windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
          ),
      )
    }
    return
  }
  val current = state as SettingsVmUiState.Ready
  val sources by viewModel.sources.collectAsStateWithLifecycle()
  LaunchedEffect(Unit) { viewModel.onEvent(SettingsEvent.LoadSources) }

  SettingsContent(
    state = current.content,
    onEditBaseUrl = { viewModel.onEvent(SettingsEvent.Open(SettingsSheet.BaseUrl)) },
    onEditModel = { viewModel.onEvent(SettingsEvent.Open(SettingsSheet.Model)) },
    onEditKey = { viewModel.onEvent(SettingsEvent.Open(SettingsSheet.Key)) },
    onEditBudget = { viewModel.onEvent(SettingsEvent.Open(SettingsSheet.Budget)) },
    onCheckConnection = viewModel::checkConnection,
    onEditSeed = { viewModel.onEvent(SettingsEvent.Open(SettingsSheet.Seed)) },
    onFrequency = { viewModel.onEvent(SettingsEvent.Frequency(it)) },
    onThemeMode = { viewModel.onEvent(SettingsEvent.Theme(it)) },
    onLanguage = { viewModel.onEvent(SettingsEvent.Language(it)) },
    onPalette = { viewModel.onEvent(SettingsEvent.Open(SettingsSheet.Palette)) },
    onPureBlack = { viewModel.onEvent(SettingsEvent.PureBlack(it)) },
    onDynamicColor = { viewModel.onEvent(SettingsEvent.DynamicColor(it)) },
    onExport = { export.launch(viewModel.exportFileName()) },
    onImport = { import.launch(arrayOf(JSON_MIME)) },
    onSources = { viewModel.onEvent(SettingsEvent.Open(SettingsSheet.Sources)) },
    onAddPlace = { viewModel.onEvent(SettingsEvent.AddPlace) },
    onOpenPlace = { viewModel.onEvent(SettingsEvent.OpenPlace(it)) },
    onOpenCarried = { viewModel.onEvent(SettingsEvent.OpenPicker(PickerTarget.Carried)) },
    onMessageShown = viewModel::onMessageShown,
    onSpeechDownload = requestDownloadModel,
    onSpeechCancel = { viewModel.onEvent(SettingsEvent.SpeechCancel) },
    onSpeechDelete = { viewModel.onEvent(SettingsEvent.SpeechDelete) },
    onSpeechDeleteConfirm = { viewModel.onEvent(SettingsEvent.SpeechDeleteConfirm) },
    onSpeechDeleteDismiss = { viewModel.onEvent(SettingsEvent.SpeechDeleteDismiss) },
    speechDeleteConfirmation = current.speechDeleteConfirmation,
    onImportConfirm = { viewModel.onEvent(SettingsEvent.ImportConfirm) },
    onImportDismiss = { viewModel.onEvent(SettingsEvent.ImportDismiss) },
    modifier = modifier,
  )

  SettingsOverlays(
    current = current,
    sources = sources,
    onEvent = handleEvent,
    dictate = dictate,
    dictationMessages = viewModel.dictationMessageEvents,
    canDownloadModel = viewModel.canDownloadModel,
    onDownloadModel = requestDownloadModel,
    mapHostFactory = mapHostFactory,
  )
}

/** Sheets and dialogs live above the screen; state and callbacks are hoisted from the Route. */
@Composable
private fun SettingsOverlays(
  current: SettingsVmUiState.Ready,
  sources: SourcesUiState,
  onEvent: (SettingsEvent) -> Unit,
  dictate: () -> Unit,
  dictationMessages: Flow<SettingsDictationMessage>,
  canDownloadModel: Boolean,
  onDownloadModel: () -> Unit,
  mapHostFactory: MapHostFactory,
) {
  val dismiss = { onEvent(SettingsEvent.Dismiss) }
  val clearKey = { onEvent(SettingsEvent.ClearKey) }.takeIf { current.content.hasKey }
  when (current.sheet) {
    SettingsSheet.BaseUrl ->
      TextValueSheet(
        title = stringResource(R.string.settings_base_url),
        value = current.draft.baseUrl,
        onValueChange = { onEvent(SettingsEvent.BaseUrl(it)) },
        onSave = { onEvent(SettingsEvent.Save) },
        onDismiss = dismiss,
        keyboardType = KeyboardType.Uri,
        error = current.draft.baseUrlError?.let { stringResource(it.labelRes()) },
      )
    SettingsSheet.Model ->
      TextValueSheet(
        title = stringResource(R.string.settings_model),
        value = current.draft.model,
        onValueChange = { onEvent(SettingsEvent.Model(it)) },
        onSave = { onEvent(SettingsEvent.Save) },
        onDismiss = dismiss,
      )
    SettingsSheet.Key ->
      ApiKeySheet(
        key = current.draft.apiKey,
        visible = current.draft.keyVisible,
        onKeyChange = { onEvent(SettingsEvent.Key(it)) },
        onToggleVisible = { onEvent(SettingsEvent.ToggleKey) },
        onSave = { onEvent(SettingsEvent.Save) },
        onClear = clearKey,
        onDismiss = dismiss,
      )
    SettingsSheet.Budget ->
      TokenBudgetSheet(
        value = current.draft.budget,
        onValueChange = { onEvent(SettingsEvent.Budget(it)) },
        onSave = { onEvent(SettingsEvent.Save) },
        onDismiss = dismiss,
      )
    SettingsSheet.Seed ->
      SeedSheet(
        value = current.draft.seed,
        onValueChange = { onEvent(SettingsEvent.Seed(it)) },
        onSave = { onEvent(SettingsEvent.Save) },
        onDismiss = dismiss,
        onDictate = dictate,
        dictationButton = current.dictationButton,
        modelDownloadMb = current.modelDownloadMb,
        modelWaiting = current.modelWaiting,
        messages = dictationMessages,
        canRetryDownload = canDownloadModel,
        onDictationRetry = onDownloadModel,
      )
    SettingsSheet.Place,
    SettingsSheet.EquipmentPicker -> PlacesOverlays(current, onEvent, dismiss)
    SettingsSheet.Map -> MapLocationOverlay(current, onEvent, mapHostFactory)
    SettingsSheet.Palette ->
      PaletteSheet(
        palette = current.content.palette,
        onPalette = { onEvent(SettingsEvent.Palette(it)) },
        onDismiss = dismiss,
      )
    SettingsSheet.Sources ->
      SourcesSheet(
        state = sources,
        onRetry = { onEvent(SettingsEvent.LoadSources) },
        onDismiss = dismiss,
      )
    null -> Unit
  }
  if (current.modelDownloadDialog) {
    SpeechModelDownloadDialog(
      totalBytes = SpeechModel.GigaAmV4.totalBytes,
      onDownload = onDownloadModel,
      onCancel = { onEvent(SettingsEvent.SpeechDownloadDismiss) },
    )
  }
}

/** The map is a full-screen dialog so system Back is the same event as Cancel. */
@Composable
private fun MapLocationOverlay(
  current: SettingsVmUiState.Ready,
  onEvent: (SettingsEvent) -> Unit,
  mapHostFactory: MapHostFactory,
) {
  val camera = current.mapCamera ?: return
  Dialog(
    onDismissRequest = { onEvent(SettingsEvent.CloseMap) },
    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
  ) {
    val dark =
      when (current.content.themeMode) {
        ThemeModeUi.System -> isSystemInDarkTheme()
        ThemeModeUi.Light -> false
        ThemeModeUi.Dark -> true
      }
    MapEditor(
      camera = camera,
      dark = dark,
      palette = mapPalette(MaterialTheme.colorScheme),
      onCancel = { onEvent(SettingsEvent.CloseMap) },
      onSet = { onEvent(SettingsEvent.SetMapLocation(it)) },
      onCameraMoved = { onEvent(SettingsEvent.MapCameraMoved(it)) },
      follow = current.mapFollow,
      factory = mapHostFactory,
    )
  }
}

/** Place and picker sheets share the same state, but the picker returns to the place sheet. */
@Composable
private fun PlacesOverlays(
  current: SettingsVmUiState.Ready,
  onEvent: (SettingsEvent) -> Unit,
  dismiss: () -> Unit,
) {
  when (current.sheet) {
    SettingsSheet.Place ->
      current.placeDraft?.let { draft ->
        PlaceSheet(
          draft = draft,
          canDelete = current.canDeletePlace,
          showDelete = current.placeExists,
          confirmDelete = current.placeDeleteConfirmation,
          pool = current.pool,
          onEvent = onEvent,
          onDismiss = dismiss,
          locationQuery = current.locationQuery,
          locationSearch = current.locationSearch,
        )
      }
    SettingsSheet.EquipmentPicker -> {
      val target = current.pickerTarget ?: PickerTarget.Carried
      EquipmentPickerSheet(
        target = target,
        query = current.query,
        suggestions = current.pickerSuggestions,
        results = current.pickerResults,
        selected =
          when (target) {
            PickerTarget.Carried -> current.carried
            is PickerTarget.Place -> current.placeDraft?.inventory?.keys.orEmpty()
          },
        onEvent = onEvent,
        onDismiss = { onEvent(SettingsEvent.ClosePicker) },
        placeName = current.placeDraft?.let { placeDisplayName(it.name, it.type) },
      )
    }
    else -> Unit
  }
}

/** Requests RECORD_AUDIO only when missing, then delegates the classified tap to the ViewModel. */
@Composable
private fun rememberDictateAction(
  onDictate: () -> Unit,
  onDenied: () -> Unit,
  onDeniedPermanently: () -> Unit,
): () -> Unit = rememberDictationPermissionRequest { result ->
  dispatchDictationPermission(
    result,
    onGranted = onDictate,
    onDenied = onDenied,
    onDeniedPermanently = onDeniedPermanently,
  )
}

private const val JSON_MIME = "application/json"
private const val PREVIEW_BUDGET = 16_000

/** In-memory collaborators shared by the preview and the synthetic screenshot test. */
internal class SettingsPreviewDeps(
  storedProfile: Profile? = Profile("Synthetic seed for the settings preview", 2),
  storedAi: AiSettings =
    AiSettings("https://synthetic.invalid/v1", "model-a", PREVIEW_BUDGET, hasKey = true),
) : SettingsRepository, EquipmentRepository {
  private val aiFlow = MutableStateFlow(storedAi)
  private val appearanceFlow = MutableStateFlow(AppearanceSettings())
  private val profileFlow = MutableStateFlow(storedProfile)
  private val equipmentFlow =
    MutableStateFlow<Map<Equipment, EquipmentStatus>>(DefaultInventory.statuses)

  /** Separate port: ProfileRepository and EquipmentRepository both declare `observe()`. */
  val profile: ProfileRepository =
    object : ProfileRepository {
      override fun observe(): Flow<Profile?> = profileFlow

      override suspend fun get(): Profile? = profileFlow.value

      override suspend fun save(profile: Profile) {
        profileFlow.value = profile
      }
    }

  var key: String? = "synthetic-key"
    private set

  val backup: SettingsPreviewBackup = SettingsPreviewBackup()

  override val ai: Flow<AiSettings> = aiFlow
  override val appearance: Flow<AppearanceSettings> = appearanceFlow
  override val onboardingCompleted: Flow<Boolean> = MutableStateFlow(true)

  override suspend fun setAiEndpoint(baseUrl: String, model: String) {
    aiFlow.value = aiFlow.value.copy(baseUrl = baseUrl, model = model)
  }

  override suspend fun setTokenBudget(tokens: Int) {
    aiFlow.value = aiFlow.value.copy(tokenBudget = tokens)
  }

  override suspend fun apiKey(): String? = key

  override suspend fun setApiKey(key: String) {
    this.key = key
    aiFlow.value = aiFlow.value.copy(hasKey = true)
  }

  override suspend fun clearApiKey() {
    key = null
    aiFlow.value = aiFlow.value.copy(hasKey = false)
  }

  override suspend fun setAppearance(value: AppearanceSettings) {
    appearanceFlow.value = value
  }

  override suspend fun setOnboardingCompleted() = Unit

  override fun observe(): Flow<Map<Equipment, EquipmentStatus>> = equipmentFlow

  override suspend fun current(): Map<Equipment, EquipmentStatus> = equipmentFlow.value

  override suspend fun setStatus(equipment: Equipment, status: EquipmentStatus) {
    equipmentFlow.value = equipmentFlow.value + (equipment to status)
  }

  override suspend fun replaceAll(statuses: Map<Equipment, EquipmentStatus>) {
    equipmentFlow.value = statuses
  }
}

/** Backup port kept separate so each synthetic collaborator stays under the function limit. */
internal class SettingsPreviewBackup : BackupService {
  var result: ImportResult = ImportResult.Imported(1, 0, 0)
  var failExport = false
  var importCalls = 0
    private set

  override suspend fun export(): String {
    if (failExport) error("synthetic export failure")
    return "synthetic backup document"
  }

  override suspend fun import(text: String): ImportResult {
    importCalls++
    return result
  }
}

internal class SettingsPreviewAi(var result: ConnectionResult = ConnectionResult.Ok) :
  ChatClientProvider, ConnectionChecker {
  val configs = mutableListOf<AiConfig>()
  var gate: CompletableDeferred<Unit>? = null

  override fun get(config: AiConfig): ChatClient {
    configs += config
    return PreviewChatClient
  }

  override suspend fun check(client: ChatClient): ConnectionResult {
    gate?.await()
    return result
  }
}

private object PreviewChatClient : ChatClient {
  override suspend fun complete(
    messages: List<ChatMessage>,
    schema: JsonObject,
    schemaName: String,
    maxTokens: Int,
  ): AiResult<ChatCompletion> = error("Not used by synthetic tests")

  override fun close() = Unit
}

internal class SettingsPreviewDocumentIo(private var text: String = "synthetic backup document") :
  DocumentIo {
  val writes = mutableListOf<Pair<String, String>>()
  val reads = mutableListOf<String>()

  override suspend fun read(uri: String): String {
    reads += uri
    return text
  }

  override suspend fun write(uri: String, text: String) {
    writes += uri to text
  }
}
