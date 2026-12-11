package com.nullnumber1.aifit.features.settings.vm

import androidx.lifecycle.ViewModelStore
import app.cash.turbine.test
import com.nullnumber1.aifit.core.data.inventory.EquipmentRepository
import com.nullnumber1.aifit.core.data.profile.Profile
import com.nullnumber1.aifit.core.data.settings.SettingsRepository
import com.nullnumber1.aifit.core.speech.Dictation
import com.nullnumber1.aifit.core.speech.DictationFailure
import com.nullnumber1.aifit.core.speech.DictationOwner
import com.nullnumber1.aifit.core.speech.DictationState
import com.nullnumber1.aifit.core.speech.SpeechModelFailure
import com.nullnumber1.aifit.core.speech.SpeechModelManager
import com.nullnumber1.aifit.core.speech.SpeechModelState
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** Dictation in the Seed sheet: transcription, one-shot messages and the model download. */
class SettingsDictationViewModelTest {
  private val dispatcher = StandardTestDispatcher()
  private val appDispatcher = StandardTestDispatcher()
  private val appScope = CoroutineScope(appDispatcher)

  @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

  @AfterTest
  fun tearDown() {
    appScope.cancel()
    Dispatchers.resetMain()
  }

  @Test
  fun `seed draft and dictated text are cut at the shared limit`() =
    runTest(dispatcher) {
      val dictation = SettingsPreviewDictation()
      val vm = viewModel(dictation = dictation, speechModels = SettingsPreviewSpeechModels())
      advanceUntilIdle()
      vm.onEvent(SettingsEvent.Open(SettingsSheet.Seed))
      vm.onEvent(SettingsEvent.Seed("x".repeat(2_001)))
      advanceUntilIdle()
      assertEquals(2_000, vm.ready.draft.seed.length)

      vm.onDictate()
      advanceUntilIdle()
      dictation.publish(DictationState.Recognized("more"))
      advanceUntilIdle()

      assertEquals(2_000, vm.ready.draft.seed.length)
    }

  @Test
  fun `dictation appends recognized text to the seed draft`() =
    runTest(dispatcher) {
      val dictation = SettingsPreviewDictation()
      val vm = viewModel(dictation = dictation, speechModels = SettingsPreviewSpeechModels())
      advanceUntilIdle()
      vm.onEvent(SettingsEvent.Open(SettingsSheet.Seed))
      vm.onEvent(SettingsEvent.Seed("before"))
      assertEquals(DictationButtonState.Idle, vm.ready.dictationButton)

      vm.onDictate()
      advanceUntilIdle()
      assertEquals(DictationButtonState.Recording, vm.ready.dictationButton)

      dictation.publish(DictationState.Recognized("text"))
      advanceUntilIdle()

      assertEquals("before text", vm.ready.draft.seed)
      assertEquals(DictationButtonState.Idle, vm.ready.dictationButton)
      assertEquals(listOf("start", "reset"), dictation.commands)
    }

  @Test
  fun `missing model opens the download dialog and confirming downloads once`() =
    runTest(dispatcher) {
      val dictation = SettingsPreviewDictation()
      val models = FakeSpeechModelManager()
      val vm = viewModel(dictation = dictation, speechModels = models)
      advanceUntilIdle()
      vm.onEvent(SettingsEvent.Open(SettingsSheet.Seed))
      vm.onEvent(SettingsEvent.Seed("before"))
      vm.onDictate()
      advanceUntilIdle()

      dictation.publish(DictationState.Failed(DictationFailure.ModelMissing))
      advanceUntilIdle()

      assertEquals("before", vm.ready.draft.seed)
      assertEquals(listOf("start", "reset"), dictation.commands)
      assertTrue(vm.ready.modelDownloadDialog)
      vm.dictationMessageEvents.test {
        expectNoEvents()
        cancelAndIgnoreRemainingEvents()
      }

      vm.downloadModel()
      appDispatcher.scheduler.advanceUntilIdle()
      advanceUntilIdle()
      assertEquals(1, models.downloadCalls)
      assertFalse(vm.ready.modelDownloadDialog)
    }

  @Test
  fun `declining the download dialog closes it without a download`() =
    runTest(dispatcher) {
      val dictation = SettingsPreviewDictation()
      val models = FakeSpeechModelManager()
      val vm = viewModel(dictation = dictation, speechModels = models)
      advanceUntilIdle()
      vm.onEvent(SettingsEvent.Open(SettingsSheet.Seed))
      vm.onDictate()
      advanceUntilIdle()

      dictation.publish(DictationState.Failed(DictationFailure.ModelMissing))
      advanceUntilIdle()
      assertTrue(vm.ready.modelDownloadDialog)

      vm.dismissModelDownload()
      advanceUntilIdle()

      assertFalse(vm.ready.modelDownloadDialog)
      assertEquals(0, models.downloadCalls)
      vm.dictationMessageEvents.test {
        expectNoEvents()
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `no dictation port leaves the button absent`() =
    runTest(dispatcher) {
      val vm = viewModel()
      advanceUntilIdle()

      assertNull(vm.ready.dictationButton)
      assertFalse(vm.canDownloadModel)
      vm.onDictate()
      assertNull(vm.ready.dictationButton)
    }

  @Test
  fun `recognition and microphone failures report one-shot messages`() =
    runTest(dispatcher) {
      val cases =
        listOf(
          DictationFailure.Microphone to SettingsDictationMessage.Microphone,
          DictationFailure.NoSpeech to SettingsDictationMessage.NoSpeech,
          DictationFailure.Recognition to SettingsDictationMessage.RecognitionFailed,
        )
      cases.forEach { (reason, message) ->
        val dictation = SettingsPreviewDictation()
        val vm = viewModel(dictation = dictation)
        advanceUntilIdle()
        vm.onEvent(SettingsEvent.Open(SettingsSheet.Seed))
        vm.onDictate()
        advanceUntilIdle()

        dictation.publish(DictationState.Failed(reason))
        advanceUntilIdle()

        assertEquals(listOf("start", "reset"), dictation.commands)
        vm.dictationMessageEvents.test {
          assertEquals(message, awaitItem())
          cancelAndIgnoreRemainingEvents()
        }
      }

      val dictation = SettingsPreviewDictation()
      val vm = viewModel(dictation = dictation)
      advanceUntilIdle()
      vm.onEvent(SettingsEvent.Open(SettingsSheet.Seed))
      vm.onDictationPermissionDenied()
      assertTrue(dictation.commands.isEmpty())
      vm.dictationMessageEvents.test {
        assertEquals(SettingsDictationMessage.Microphone, awaitItem())
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `model download shows progress and reports only a requested failure`() =
    runTest(dispatcher) {
      val dictation = SettingsPreviewDictation()
      val models = SettingsPreviewSpeechModels()
      val vm = viewModel(dictation = dictation, speechModels = models)
      advanceUntilIdle()
      assertTrue(vm.canDownloadModel)
      vm.onEvent(SettingsEvent.Open(SettingsSheet.Seed))

      models.publish(SpeechModelState.Failed(SpeechModelFailure.Network, 167_000_000L))
      advanceUntilIdle()
      vm.dictationMessageEvents.test {
        expectNoEvents()
        cancelAndIgnoreRemainingEvents()
      }

      vm.downloadModel()
      appDispatcher.scheduler.advanceUntilIdle()
      assertEquals(1, models.downloads)
      models.publish(SpeechModelState.Downloading(45_000_000L, 167_000_000L))
      advanceUntilIdle()
      assertEquals(45 to 167, vm.ready.modelDownloadMb)
      assertEquals(DictationButtonState.Busy, vm.ready.dictationButton)
      vm.onDictate()
      assertTrue(dictation.commands.isEmpty())

      models.publish(SpeechModelState.Failed(SpeechModelFailure.Network, 167_000_000L))
      advanceUntilIdle()
      assertNull(vm.ready.modelDownloadMb)
      assertEquals(DictationButtonState.Idle, vm.ready.dictationButton)
      vm.dictationMessageEvents.test {
        assertEquals(SettingsDictationMessage.ModelDownloadFailed, awaitItem())
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `model download survives leaving the settings screen`() =
    runTest(dispatcher) {
      val gate = CompletableDeferred<Unit>()
      var completed = 0
      val models =
        object : SpeechModelManager by SettingsPreviewSpeechModels() {
          override suspend fun download() {
            gate.await()
            completed++
          }
        }
      val vm = viewModel(speechModels = models)
      val store = ViewModelStore().apply { put("settings", vm) }
      advanceUntilIdle()

      vm.downloadModel()
      appDispatcher.scheduler.advanceUntilIdle()
      assertEquals(0, completed)

      store.clear()
      gate.complete(Unit)
      appDispatcher.scheduler.advanceUntilIdle()
      assertEquals(1, completed)
    }

  @Test
  fun `dictation ending after the seed sheet closes does not edit the draft`() =
    runTest(dispatcher) {
      val dictation = SettingsPreviewDictation()
      val vm = viewModel(dictation = dictation)
      advanceUntilIdle()
      vm.onEvent(SettingsEvent.Open(SettingsSheet.Seed))
      vm.onEvent(SettingsEvent.Seed("before"))
      vm.onDictate()
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.Dismiss)
      dictation.publish(DictationState.Recognized("late"))
      advanceUntilIdle()

      assertEquals("", vm.ready.draft.seed)
      assertEquals(listOf("start", "cancel"), dictation.commands)
    }

  @Test
  fun `saving the seed while recording cancels dictation and stores the draft`() =
    runTest(dispatcher) {
      val dictation = SettingsPreviewDictation()
      val deps = SettingsPreviewDeps()
      val vm = viewModel(deps, dictation = dictation)
      advanceUntilIdle()
      vm.onEvent(SettingsEvent.Open(SettingsSheet.Seed))
      vm.onEvent(SettingsEvent.Seed("before"))
      vm.onDictate()
      advanceUntilIdle()
      assertEquals(listOf("start"), dictation.commands)

      vm.onEvent(SettingsEvent.Save)
      advanceUntilIdle()

      assertEquals(listOf("start", "cancel"), dictation.commands)
      assertEquals(Profile("before", 2), deps.profile.get())
      assertNull(vm.ready.sheet)

      dictation.publish(DictationState.Failed(DictationFailure.ModelMissing))
      dictation.publish(DictationState.Recognized("late"))
      advanceUntilIdle()
      assertEquals("", vm.ready.draft.seed)
      vm.dictationMessageEvents.test {
        expectNoEvents()
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `a foreign recording leaves the seed and messages alone and makes the button busy`() =
    runTest(dispatcher) {
      val dictation = SettingsPreviewDictation()
      val vm = viewModel(dictation = dictation)
      advanceUntilIdle()
      vm.onEvent(SettingsEvent.Open(SettingsSheet.Seed))
      vm.onEvent(SettingsEvent.Seed("before"))

      val foreign = DictationOwner(dictation)
      foreign.start()
      advanceUntilIdle()
      val commandsAfterStart = dictation.commands.toList()

      assertEquals("before", vm.ready.draft.seed)
      assertEquals(DictationButtonState.Busy, vm.ready.dictationButton)

      vm.onDictate()
      dictation.publish(DictationState.Recognized("foreign text"))
      dictation.publish(DictationState.Failed(DictationFailure.ModelMissing))
      advanceUntilIdle()

      assertEquals("before", vm.ready.draft.seed)
      assertEquals(commandsAfterStart, dictation.commands)
      vm.dictationMessageEvents.test {
        expectNoEvents()
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `closing the sheet and clearing the screen do not cancel a foreign recording`() =
    runTest(dispatcher) {
      val dictation = SettingsPreviewDictation()
      val vm = viewModel(dictation = dictation)
      advanceUntilIdle()
      val foreign = DictationOwner(dictation)
      foreign.start()
      advanceUntilIdle()
      val commandsAfterStart = dictation.commands.toList()

      vm.onEvent(SettingsEvent.Dismiss)
      advanceUntilIdle()
      assertEquals(commandsAfterStart, dictation.commands)
      assertEquals(DictationState.Recording(0L), dictation.state.value)

      ViewModelStore().apply { put("settings", vm) }.clear()
      advanceUntilIdle()
      assertEquals(commandsAfterStart, dictation.commands)
      assertEquals(DictationState.Recording(0L), dictation.state.value)
    }

  private fun viewModel(
    deps: SettingsPreviewDeps = SettingsPreviewDeps(),
    ai: SettingsPreviewAi = SettingsPreviewAi(),
    documents: SettingsPreviewDocumentIo = SettingsPreviewDocumentIo(),
    clock: Clock = Clock.System,
    zone: ZoneId = ZoneId.of("UTC"),
    settings: SettingsRepository = deps,
    equipment: EquipmentRepository = deps,
    dictation: Dictation? = null,
    speechModels: SpeechModelManager? = null,
    scope: CoroutineScope = appScope,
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
      dictation,
      speechModels,
      scope,
      places = FakePlaces(),
      pool = FakePool(),
      carried = FakeCarried(),
    )

  private val SettingsViewModel.ready: SettingsVmUiState.Ready
    get() = state.value as SettingsVmUiState.Ready
}
