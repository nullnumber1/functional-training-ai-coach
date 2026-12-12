package com.nullnumber1.aifit.features.settings.vm

import app.cash.turbine.test
import com.nullnumber1.aifit.core.ai.client.AiConfig
import com.nullnumber1.aifit.core.ai.client.AiError
import com.nullnumber1.aifit.core.ai.usecase.ConnectionResult
import com.nullnumber1.aifit.core.data.backup.ImportResult
import com.nullnumber1.aifit.core.data.inventory.EquipmentRepository
import com.nullnumber1.aifit.core.data.profile.Profile
import com.nullnumber1.aifit.core.data.settings.AiSettings
import com.nullnumber1.aifit.core.data.settings.AppLocaleSource
import com.nullnumber1.aifit.core.data.settings.AppearanceSettings
import com.nullnumber1.aifit.core.data.settings.PaletteSetting
import com.nullnumber1.aifit.core.data.settings.SettingsRepository
import com.nullnumber1.aifit.core.data.settings.ThemeModeSetting
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Source
import com.nullnumber1.aifit.core.speech.SpeechModel
import com.nullnumber1.aifit.core.speech.SpeechModelFailure
import com.nullnumber1.aifit.core.speech.SpeechModelState
import com.nullnumber1.aifit.features.settings.ConnectionFailureUi
import com.nullnumber1.aifit.features.settings.ConnectionUi
import com.nullnumber1.aifit.features.settings.EquipmentSummary
import com.nullnumber1.aifit.features.settings.PaletteUi
import com.nullnumber1.aifit.features.settings.SettingsMessage
import com.nullnumber1.aifit.features.settings.SpeechFailureUi
import com.nullnumber1.aifit.features.settings.SpeechModelUi
import com.nullnumber1.aifit.features.settings.ThemeModeUi
import com.nullnumber1.aifit.features.settings.toMegabytes
import java.io.IOException
import java.lang.reflect.Modifier
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

private const val BASE_URL = "https://synthetic.invalid/v1"
private const val MODEL = "model-a"
private const val KEY = "synthetic-key"

class SettingsViewModelTest {
  private val dispatcher = StandardTestDispatcher()

  @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `state combines stored and local values`() =
    runTest(dispatcher) {
      val deps =
        SettingsPreviewDeps(
          storedProfile = Profile("stored seed", 3),
          storedAi = AiSettings(BASE_URL, MODEL, 8_000, hasKey = true),
        )
      val vm = viewModel(deps)
      advanceUntilIdle()

      val state = vm.ready
      assertEquals(BASE_URL, state.content.baseUrl)
      assertEquals(MODEL, state.content.model)
      assertEquals(8_000, state.content.tokenBudget)
      assertTrue(state.content.hasKey)
      assertEquals("stored seed", state.content.seedPreview)
      assertEquals(3, state.content.frequency)
      assertEquals(EquipmentSummary(11, 0, 5), state.content.equipmentSummary)
      assertEquals(ThemeModeUi.System, state.content.themeMode)
      assertEquals(16, state.equipment.size)
      assertNull(state.sheet)
    }

  @Test
  fun `open sheet and draft edits are observable`() =
    runTest(dispatcher) {
      val vm = viewModel()
      advanceUntilIdle()
      vm.state.test {
        assertNull((awaitItem() as SettingsVmUiState.Ready).sheet)
        vm.onEvent(SettingsEvent.Open(SettingsSheet.Seed))
        val opened = awaitItem() as SettingsVmUiState.Ready
        assertEquals(SettingsSheet.Seed, opened.sheet)
        assertEquals("Synthetic seed for the settings preview", opened.draft.seed)
        vm.onEvent(SettingsEvent.Seed("edited seed"))
        assertEquals("edited seed", (awaitItem() as SettingsVmUiState.Ready).draft.seed)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `each sheet writes through its port and closes`() =
    runTest(dispatcher) {
      val deps = SettingsPreviewDeps()
      val vm = viewModel(deps)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.Open(SettingsSheet.BaseUrl))
      vm.onEvent(SettingsEvent.BaseUrl("  https://new.invalid/v1  "))
      vm.onEvent(SettingsEvent.Save)
      advanceUntilIdle()
      assertEquals("https://new.invalid/v1", deps.ai.first().baseUrl)

      vm.onEvent(SettingsEvent.Open(SettingsSheet.Model))
      vm.onEvent(SettingsEvent.Model("model-b"))
      vm.onEvent(SettingsEvent.Save)
      advanceUntilIdle()
      assertEquals("model-b", deps.ai.first().model)

      vm.onEvent(SettingsEvent.Open(SettingsSheet.Key))
      vm.onEvent(SettingsEvent.Key("  fresh-key  "))
      vm.onEvent(SettingsEvent.Save)
      advanceUntilIdle()
      assertEquals("fresh-key", deps.key)

      vm.onEvent(SettingsEvent.Open(SettingsSheet.Budget))
      vm.onEvent(SettingsEvent.Budget(32_000))
      vm.onEvent(SettingsEvent.Save)
      advanceUntilIdle()
      assertEquals(32_000, deps.ai.first().tokenBudget)

      vm.onEvent(SettingsEvent.Open(SettingsSheet.Seed))
      vm.onEvent(SettingsEvent.Seed("  new seed  "))
      vm.onEvent(SettingsEvent.Save)
      advanceUntilIdle()
      assertEquals(Profile("new seed", 2), deps.profile.get())
      assertNull(vm.ready.sheet)
    }

  @Test
  fun `invalid base url is not saved and keeps the sheet open`() =
    runTest(dispatcher) {
      val deps = SettingsPreviewDeps()
      val vm = viewModel(deps)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.Open(SettingsSheet.BaseUrl))
      vm.onEvent(SettingsEvent.BaseUrl("http://synthetic.invalid"))
      advanceUntilIdle()
      assertEquals(BaseUrlErrorUi.NotHttps, vm.ready.draft.baseUrlError)
      vm.onEvent(SettingsEvent.Save)
      advanceUntilIdle()
      assertEquals(BASE_URL, deps.ai.first().baseUrl)
      assertEquals(SettingsSheet.BaseUrl, vm.ready.sheet)

      vm.onEvent(SettingsEvent.BaseUrl("https://fixed.invalid/v1"))
      advanceUntilIdle()
      assertNull(vm.ready.draft.baseUrlError)
      vm.onEvent(SettingsEvent.Save)
      advanceUntilIdle()
      assertEquals("https://fixed.invalid/v1", deps.ai.first().baseUrl)
    }

  @Test
  fun `clearing the key writes the port and hides the sheet`() =
    runTest(dispatcher) {
      val deps = SettingsPreviewDeps()
      val vm = viewModel(deps)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.Open(SettingsSheet.Key))
      vm.onEvent(SettingsEvent.ClearKey)
      advanceUntilIdle()

      assertNull(deps.key)
      assertFalse(deps.ai.first().hasKey)
      assertNull(vm.ready.sheet)
    }

  @Test
  fun `frequency equipment and appearance are saved immediately`() =
    runTest(dispatcher) {
      val deps = SettingsPreviewDeps()
      val vm = viewModel(deps)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.Frequency(3))
      vm.onEvent(SettingsEvent.EquipmentStatusChanged(Equipment.Barbell, EquipmentStatus.Missing))
      vm.onEvent(SettingsEvent.Theme(ThemeModeUi.Dark))
      vm.onEvent(SettingsEvent.PureBlack(true))
      vm.onEvent(SettingsEvent.DynamicColor(true))
      advanceUntilIdle()

      assertEquals(3, deps.profile.get()?.frequencyPerWeek)
      assertEquals(EquipmentStatus.Missing, deps.current()[Equipment.Barbell])
      assertEquals(
        AppearanceSettings(ThemeModeSetting.Dark, pureBlack = true, dynamicColor = true),
        deps.appearance.first(),
      )
      assertEquals(ThemeModeUi.Dark, vm.ready.content.themeMode)
      assertTrue(vm.ready.content.pureBlack)
    }

  @Test
  fun `palette choice is written immediately and dynamic keeps the seed`() =
    runTest(dispatcher) {
      val deps = SettingsPreviewDeps()
      val vm = viewModel(deps)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.Palette(PaletteUi.Ocean))
      advanceUntilIdle()
      assertEquals(PaletteSetting.Ocean, deps.appearance.first().palette)
      assertFalse(deps.appearance.first().dynamicColor)
      assertEquals(PaletteUi.Ocean, vm.ready.content.palette)

      vm.onEvent(SettingsEvent.DynamicColor(true))
      vm.onEvent(SettingsEvent.Palette(PaletteUi.Dynamic))
      advanceUntilIdle()
      assertTrue(deps.appearance.first().dynamicColor)
      assertEquals(PaletteSetting.Ocean, deps.appearance.first().palette)
      assertEquals(PaletteUi.Dynamic, vm.ready.content.palette)

      vm.onEvent(SettingsEvent.Palette(PaletteUi.Neon))
      advanceUntilIdle()
      assertFalse(deps.appearance.first().dynamicColor)
      assertEquals(PaletteSetting.Neon, deps.appearance.first().palette)
    }

  @Test
  fun `connection check uses stored settings and maps a missing key`() =
    runTest(dispatcher) {
      val deps = SettingsPreviewDeps()
      val ai = SettingsPreviewAi()
      val vm = viewModel(deps, ai)
      advanceUntilIdle()
      deps.clearApiKey()
      advanceUntilIdle()

      vm.checkConnection()
      advanceUntilIdle()
      assertEquals(
        ConnectionUi.Failed(ConnectionFailureUi.NotConfigured),
        vm.ready.content.connection,
      )
      assertTrue(ai.configs.isEmpty())

      deps.setApiKey(KEY)
      vm.checkConnection()
      advanceUntilIdle()
      assertEquals(ConnectionUi.Ok, vm.ready.content.connection)
      assertEquals(AiConfig(BASE_URL, MODEL, KEY), ai.configs.single())

      val failed = viewModel(ai = SettingsPreviewAi(ConnectionResult.Failed(AiError.Http(401, ""))))
      advanceUntilIdle()
      failed.checkConnection()
      advanceUntilIdle()
      assertEquals(
        ConnectionUi.Failed(ConnectionFailureUi.Unauthorized),
        failed.ready.content.connection,
      )
    }

  @Test
  fun `a check result from a changed configuration is discarded`() =
    runTest(dispatcher) {
      val deps = SettingsPreviewDeps()
      val ai = SettingsPreviewAi().apply { gate = CompletableDeferred() }
      val vm = viewModel(deps, ai)
      advanceUntilIdle()

      vm.checkConnection()
      advanceUntilIdle()
      assertEquals(ConnectionUi.Checking, vm.ready.content.connection)

      deps.setApiKey("other-key")
      ai.gate!!.complete(Unit)
      advanceUntilIdle()
      assertEquals(ConnectionUi.Idle, vm.ready.content.connection)
      assertEquals(listOf(AiConfig(BASE_URL, MODEL, KEY)), ai.configs)
    }

  @Test
  fun `clearing a key cancels the in-flight check and releases the next one`() =
    runTest(dispatcher) {
      val deps = SettingsPreviewDeps()
      val ai = SettingsPreviewAi().apply { gate = CompletableDeferred() }
      val vm = viewModel(deps, ai)
      advanceUntilIdle()

      vm.checkConnection()
      advanceUntilIdle()
      assertEquals(ConnectionUi.Checking, vm.ready.content.connection)

      vm.onEvent(SettingsEvent.Open(SettingsSheet.Key))
      vm.onEvent(SettingsEvent.ClearKey)
      advanceUntilIdle()
      assertEquals(ConnectionUi.Idle, vm.ready.content.connection)
      assertNull(deps.key)

      ai.gate!!.complete(Unit)
      advanceUntilIdle()
      assertEquals(ConnectionUi.Idle, vm.ready.content.connection)

      deps.setApiKey(KEY)
      ai.gate = CompletableDeferred()
      vm.checkConnection()
      advanceUntilIdle()
      assertEquals(ConnectionUi.Checking, vm.ready.content.connection)
      ai.gate!!.complete(Unit)
      advanceUntilIdle()
      assertEquals(ConnectionUi.Ok, vm.ready.content.connection)
      assertEquals(
        listOf(AiConfig(BASE_URL, MODEL, KEY), AiConfig(BASE_URL, MODEL, KEY)),
        ai.configs,
      )
    }

  @Test
  fun `incomplete drafts keep their sheets open`() =
    runTest(dispatcher) {
      val noModel = SettingsPreviewDeps(storedAi = AiSettings(BASE_URL, "", 8_000, true))
      val noModelVm = viewModel(noModel)
      advanceUntilIdle()
      noModelVm.onEvent(SettingsEvent.Open(SettingsSheet.BaseUrl))
      noModelVm.onEvent(SettingsEvent.BaseUrl("https://fixed.invalid/v1"))
      noModelVm.onEvent(SettingsEvent.Save)
      advanceUntilIdle()
      assertEquals(SettingsSheet.BaseUrl, noModelVm.ready.sheet)
      assertEquals(BASE_URL, noModel.ai.first().baseUrl)

      val noBaseUrl = SettingsPreviewDeps(storedAi = AiSettings("", MODEL, 8_000, true))
      val noBaseUrlVm = viewModel(noBaseUrl)
      advanceUntilIdle()
      noBaseUrlVm.onEvent(SettingsEvent.Open(SettingsSheet.Model))
      noBaseUrlVm.onEvent(SettingsEvent.Model("model-b"))
      noBaseUrlVm.onEvent(SettingsEvent.Save)
      advanceUntilIdle()
      assertEquals(SettingsSheet.Model, noBaseUrlVm.ready.sheet)
      assertEquals(MODEL, noBaseUrl.ai.first().model)

      val noSeed = SettingsPreviewDeps(storedProfile = null)
      val noSeedVm = viewModel(noSeed)
      advanceUntilIdle()
      noSeedVm.onEvent(SettingsEvent.Open(SettingsSheet.Seed))
      noSeedVm.onEvent(SettingsEvent.Seed("  "))
      noSeedVm.onEvent(SettingsEvent.Save)
      advanceUntilIdle()
      assertEquals(SettingsSheet.Seed, noSeedVm.ready.sheet)
      assertNull(noSeed.profile.get())
    }

  @Test
  fun `export name and both export outcomes are reported`() =
    runTest(dispatcher) {
      val deps = SettingsPreviewDeps()
      val documents = SettingsPreviewDocumentIo()
      val vm =
        viewModel(
          deps,
          documents = documents,
          clock = FixedClock(Instant.parse("2026-12-07T23:30:00Z")),
        )
      advanceUntilIdle()
      assertEquals("aifit-backup-2026-12-07.json", vm.exportFileName())
      val east =
        viewModel(
          clock = FixedClock(Instant.parse("2026-12-07T23:30:00Z")),
          zone = ZoneId.of("Pacific/Kiritimati"),
        )
      assertEquals("aifit-backup-2026-12-08.json", east.exportFileName())

      vm.export("content://synthetic/export")
      advanceUntilIdle()
      assertEquals(
        listOf("content://synthetic/export" to "synthetic backup document"),
        documents.writes,
      )
      assertEquals(SettingsMessage.Exported, vm.ready.content.message)
      vm.onMessageShown()
      advanceUntilIdle()
      assertNull(vm.ready.content.message)

      deps.backup.failExport = true
      vm.export("content://synthetic/export")
      advanceUntilIdle()
      assertEquals(SettingsMessage.ExportFailed, vm.ready.content.message)
      assertFalse(vm.ready.content.busy)
    }

  @Test
  fun `import is not exposed outside the confirmation events`() {
    val publicImports =
      SettingsViewModel::class.java.declaredMethods.filter {
        it.name == "import" && Modifier.isPublic(it.modifiers)
      }
    assertTrue(
      publicImports.isEmpty(),
      "import must be reachable only through ImportSelected and ImportConfirm: $publicImports",
    )
  }

  @Test
  fun `confirmation maps backup outcomes`() =
    runTest(dispatcher) {
      val cases =
        listOf(
          ImportResult.Imported(2, 1, 0) to SettingsMessage.Imported,
          ImportResult.UnsupportedVersion(9) to SettingsMessage.ImportUnsupportedVersion,
          ImportResult.Invalid("synthetic bad file") to SettingsMessage.ImportInvalid,
        )
      cases.forEach { (result, expected) ->
        val documents = SettingsPreviewDocumentIo()
        val vm =
          viewModel(
            deps = SettingsPreviewDeps().apply { backup.result = result },
            documents = documents,
          )
        advanceUntilIdle()
        vm.onEvent(SettingsEvent.ImportSelected("content://synthetic/backup"))
        advanceUntilIdle()
        assertTrue(documents.reads.isEmpty())
        vm.onEvent(SettingsEvent.ImportConfirm)
        advanceUntilIdle()
        assertEquals(expected, vm.ready.content.message)
        assertFalse(vm.ready.content.busy)
      }
    }

  @Test
  fun `import waits for confirmation and reads the selected file only once`() =
    runTest(dispatcher) {
      val deps = SettingsPreviewDeps()
      val documents = SettingsPreviewDocumentIo()
      val vm = viewModel(deps, documents = documents)
      advanceUntilIdle()
      val uri = "content://synthetic/backup"

      vm.onEvent(SettingsEvent.ImportSelected(uri))
      advanceUntilIdle()
      assertEquals(uri, vm.ready.content.importConfirmationUri)
      assertTrue(documents.reads.isEmpty())
      assertEquals(0, deps.backup.importCalls)

      vm.onEvent(SettingsEvent.ImportDismiss)
      advanceUntilIdle()
      assertNull(vm.ready.content.importConfirmationUri)
      assertTrue(documents.reads.isEmpty())
      assertEquals(0, deps.backup.importCalls)

      vm.onEvent(SettingsEvent.ImportSelected(uri))
      advanceUntilIdle()
      assertEquals(uri, vm.ready.content.importConfirmationUri)
      assertEquals(0, deps.backup.importCalls)

      vm.onEvent(SettingsEvent.ImportConfirm)
      advanceUntilIdle()
      assertEquals(listOf(uri), documents.reads)
      assertEquals(1, deps.backup.importCalls)
      assertNull(vm.ready.content.importConfirmationUri)
      assertEquals(SettingsMessage.Imported, vm.ready.content.message)

      // A second confirmation without a new selection is a no-op.
      vm.onEvent(SettingsEvent.ImportConfirm)
      advanceUntilIdle()
      assertEquals(listOf(uri), documents.reads)
      assertEquals(1, deps.backup.importCalls)
    }

  @Test
  fun `failed inventory write is reported and can be dismissed`() =
    runTest(dispatcher) {
      val deps = SettingsPreviewDeps()
      val vm =
        viewModel(
          deps,
          equipment =
            FailingEquipmentRepository(deps, IllegalStateException("synthetic inventory failure")),
        )
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.EquipmentStatusChanged(Equipment.Barbell, EquipmentStatus.Missing))
      advanceUntilIdle()

      assertEquals(SettingsMessage.SaveFailed, vm.ready.content.message)
      vm.onMessageShown()
      advanceUntilIdle()
      assertNull(vm.ready.content.message)
    }

  @Test
  fun `failed theme write is reported`() =
    runTest(dispatcher) {
      val deps = SettingsPreviewDeps()
      val vm =
        viewModel(
          deps,
          settings =
            FailingSettingsRepository(deps, IllegalStateException("synthetic theme failure")),
        )
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.Theme(ThemeModeUi.Dark))
      advanceUntilIdle()

      assertEquals(SettingsMessage.SaveFailed, vm.ready.content.message)
      assertEquals(ThemeModeUi.System, vm.ready.content.themeMode)
    }

  @Test
  fun `failed sheet save keeps the draft and reports the failure`() =
    runTest(dispatcher) {
      val deps = SettingsPreviewDeps()
      val vm =
        viewModel(
          deps,
          settings =
            FailingSettingsRepository(deps, IllegalStateException("synthetic save failure")),
        )
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.Open(SettingsSheet.BaseUrl))
      vm.onEvent(SettingsEvent.BaseUrl("https://new.invalid/v1"))
      advanceUntilIdle()
      vm.onEvent(SettingsEvent.Save)
      advanceUntilIdle()

      assertEquals(SettingsSheet.BaseUrl, vm.ready.sheet)
      assertEquals("https://new.invalid/v1", vm.ready.draft.baseUrl)
      assertEquals(SettingsMessage.SaveFailed, vm.ready.content.message)
      assertEquals(BASE_URL, deps.ai.first().baseUrl)
    }

  @Test
  fun `cancelled write is not reported as a save failure`() =
    runTest(dispatcher) {
      val deps = SettingsPreviewDeps()
      val vm =
        viewModel(
          deps,
          equipment =
            FailingEquipmentRepository(deps, CancellationException("synthetic cancellation")),
        )
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.EquipmentStatusChanged(Equipment.Barbell, EquipmentStatus.Missing))
      advanceUntilIdle()
      assertNull(vm.ready.content.message)

      // The cancelled child leaves the ViewModel scope usable for the next write.
      vm.onEvent(SettingsEvent.Frequency(3))
      advanceUntilIdle()
      assertEquals(3, deps.profile.get()?.frequencyPerWeek)
      assertNull(vm.ready.content.message)
    }

  @Test
  fun `failed settings read reaches Error and retryLoad returns to Ready`() =
    runTest(dispatcher) {
      val deps = SettingsPreviewDeps()
      val settings = FailingReadSettingsRepository(deps, IOException("synthetic DataStore failure"))
      val vm = viewModel(settings = settings)

      vm.state.test {
        assertTrue(awaitItem() is SettingsVmUiState.Ready)
        advanceUntilIdle()
        assertEquals(SettingsVmUiState.Error, expectMostRecentItem())

        settings.failure = null
        vm.retryLoad()
        advanceUntilIdle()
        val ready = expectMostRecentItem() as SettingsVmUiState.Ready
        assertEquals(BASE_URL, ready.content.baseUrl)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `cancellation is not converted into a settings Error`() =
    runTest(dispatcher) {
      val deps = SettingsPreviewDeps()
      val settings =
        FailingReadSettingsRepository(deps, CancellationException("synthetic cancellation"))
      val vm = viewModel(settings = settings)

      advanceUntilIdle()
      assertTrue(vm.state.value is SettingsVmUiState.Ready)
    }

  @Test
  fun `speech states map to UI states and bytes round to whole megabytes`() =
    runTest(dispatcher) {
      val speech = FakeSpeechModelManager()
      val vm = viewModel(speech = speech)
      val archive = SpeechModel.GigaAmV4.totalBytes
      val cases =
        listOf(
          SpeechModelState.NotInstalled(archive) to SpeechModelUi.NotInstalled(archive),
          SpeechModelState.Downloading(45_000_000L, archive) to
            SpeechModelUi.Downloading(45_000_000L, archive),
          SpeechModelState.Installing to SpeechModelUi.Installing,
          SpeechModelState.Ready(248_000_000L) to SpeechModelUi.Ready(248_000_000L),
          SpeechModelState.Failed(SpeechModelFailure.Network, archive) to
            SpeechModelUi.Failed(SpeechFailureUi.Network, archive),
          SpeechModelState.Failed(SpeechModelFailure.Checksum, archive) to
            SpeechModelUi.Failed(SpeechFailureUi.Checksum, archive),
          SpeechModelState.Failed(SpeechModelFailure.Storage, archive) to
            SpeechModelUi.Failed(SpeechFailureUi.Storage, archive),
        )
      advanceUntilIdle()
      cases.forEach { (domain, ui) ->
        speech.emit(domain)
        advanceUntilIdle()
        assertEquals(ui, vm.ready.content.speech)
      }
      assertEquals(247, archive.toMegabytes())
    }

  @Test
  fun `a new view model cancels a download started by the previous one`() =
    runTest(dispatcher) {
      val archive = SpeechModel.GigaAmV4.totalBytes
      val speech = FakeSpeechModelManager().apply { gate = CompletableDeferred() }
      val scope = CoroutineScope(dispatcher)
      val downloads = SpeechDownloadController(speech, scope)
      val first = viewModel(speech = speech, appScope = scope, downloads = downloads)

      first.onEvent(SettingsEvent.SpeechDownload)
      advanceUntilIdle()
      first.onEvent(SettingsEvent.SpeechDownload)
      advanceUntilIdle()
      assertEquals(1, speech.downloadCalls)
      speech.emit(SpeechModelState.Downloading(10L, archive))
      advanceUntilIdle()
      assertEquals(SpeechModelUi.Downloading(10L, archive), first.ready.content.speech)

      val second = viewModel(speech = speech, appScope = scope, downloads = downloads)
      second.onEvent(SettingsEvent.SpeechCancel)
      advanceUntilIdle()
      assertEquals(1, speech.cancellations)
      second.onEvent(SettingsEvent.SpeechDownload)
      advanceUntilIdle()
      assertEquals(2, speech.downloadCalls)
    }

  @Test
  fun `model is deleted only after the confirmation event`() =
    runTest(dispatcher) {
      val archive = SpeechModel.GigaAmV4.totalBytes
      val speech = FakeSpeechModelManager()
      speech.emit(SpeechModelState.Ready(248_000_000L))
      val vm = viewModel(speech = speech)
      advanceUntilIdle()
      assertEquals(SpeechModelUi.Ready(248_000_000L), vm.ready.content.speech)

      vm.onEvent(SettingsEvent.SpeechDelete)
      advanceUntilIdle()
      assertEquals(0, speech.deleteCalls)
      assertTrue(vm.ready.speechDeleteConfirmation)

      vm.onEvent(SettingsEvent.SpeechDeleteDismiss)
      advanceUntilIdle()
      assertEquals(0, speech.deleteCalls)
      assertFalse(vm.ready.speechDeleteConfirmation)

      vm.onEvent(SettingsEvent.SpeechDelete)
      vm.onEvent(SettingsEvent.SpeechDeleteConfirm)
      advanceUntilIdle()
      assertEquals(1, speech.deleteCalls)
      assertFalse(vm.ready.speechDeleteConfirmation)
      assertEquals(SpeechModelUi.NotInstalled(archive), vm.ready.content.speech)
    }

  @Test
  fun `sources are read on demand with empty and error states`() =
    runTest(dispatcher) {
      val deps = SettingsPreviewDeps()
      var result: Result<List<Source>> =
        Result.success(listOf(Source("Rules", "https://example.invalid", "official")))
      val vm =
        viewModel(
          settings =
            object : SettingsRepository by deps {
              override suspend fun sources(): Result<List<Source>> = result
            },
        )

      vm.onEvent(SettingsEvent.LoadSources)
      advanceUntilIdle()
      assertEquals(SourcesUiState.Ready(result.getOrThrow()), vm.sources.value)

      result = Result.success(emptyList())
      vm.onEvent(SettingsEvent.LoadSources)
      advanceUntilIdle()
      assertEquals(SourcesUiState.Empty, vm.sources.value)

      result = Result.failure(IOException("synthetic sources failure"))
      vm.onEvent(SettingsEvent.LoadSources)
      advanceUntilIdle()
      assertEquals(SourcesUiState.Error, vm.sources.value)
    }

  private fun viewModel(
    deps: SettingsPreviewDeps = SettingsPreviewDeps(),
    ai: SettingsPreviewAi = SettingsPreviewAi(),
    documents: SettingsPreviewDocumentIo = SettingsPreviewDocumentIo(),
    clock: Clock = Clock.System,
    zone: ZoneId = ZoneId.of("UTC"),
    settings: SettingsRepository = deps,
    equipment: EquipmentRepository = deps,
    speech: FakeSpeechModelManager = FakeSpeechModelManager(),
    appScope: CoroutineScope = CoroutineScope(dispatcher),
    downloads: SpeechDownloadController = SpeechDownloadController(speech, appScope),
    appLocales: AppLocaleSource = FakeAppLocaleSource(),
  ) =
    SettingsViewModel(
      settings,
      deps.profile,
      equipment,
      deps.backup,
      ai,
      ai,
      documents,
      clock,
      zone,
      speechModels = speech,
      appScope = appScope,
      speechDownloads = downloads,
      appLocales = appLocales,
      places = FakePlaces(),
      pool = FakePool(),
      carried = FakeCarried(),
    )
}

private class FailingEquipmentRepository(
  delegate: EquipmentRepository,
  private val failure: Throwable,
) : EquipmentRepository by delegate {
  override suspend fun setStatus(equipment: Equipment, status: EquipmentStatus): Unit =
    throw failure
}

private class FailingSettingsRepository(
  delegate: SettingsRepository,
  private val failure: Throwable,
) : SettingsRepository by delegate {
  override suspend fun setAppearance(value: AppearanceSettings): Unit = throw failure

  override suspend fun setAiEndpoint(baseUrl: String, model: String): Unit = throw failure
}

/** Fails each collection of the AI read and can be repaired for the retry assertion. */
private class FailingReadSettingsRepository(
  private val delegate: SettingsRepository,
  failure: Throwable? = null,
) : SettingsRepository by delegate {
  var failure: Throwable? = failure

  override val ai: Flow<AiSettings>
    get() = failure?.let { thrown -> flow { throw thrown } } ?: delegate.ai
}

private val SettingsViewModel.ready: SettingsVmUiState.Ready
  get() = state.value as SettingsVmUiState.Ready

private class FixedClock(private val instant: Instant) : Clock {
  override fun now(): Instant = instant
}
