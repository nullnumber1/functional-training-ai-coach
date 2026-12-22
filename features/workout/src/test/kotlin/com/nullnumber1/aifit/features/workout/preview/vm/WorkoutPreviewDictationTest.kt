package com.nullnumber1.aifit.features.workout.preview.vm

import androidx.lifecycle.ViewModelStore
import app.cash.turbine.test
import com.nullnumber1.aifit.core.ai.usecase.ReworkOutcome
import com.nullnumber1.aifit.core.ai.usecase.WorkoutReworker
import com.nullnumber1.aifit.core.speech.DictationFailure
import com.nullnumber1.aifit.core.speech.DictationState
import com.nullnumber1.aifit.core.speech.SpeechModelFailure
import com.nullnumber1.aifit.core.speech.SpeechModelState
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.features.workout.preview.PreviewMessage
import com.nullnumber1.aifit.features.workout.preview.PreviewUiState
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/**
 * Dictation of the preview feedback line: one microphone, shared with the rest of the app (F11).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutPreviewDictationTest {
  private val dispatcher = StandardTestDispatcher()
  private val appDispatcher = StandardTestDispatcher()
  private val appScope = CoroutineScope(appDispatcher)

  @BeforeTest
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @AfterTest
  fun tearDown() {
    Dispatchers.resetMain()
    appScope.cancel()
  }

  @Test
  fun `dictation starts on the first tap and stops on the second`() =
    runTest(dispatcher) {
      val dictation = FakeDictation()
      val vm = viewModel(dictation = dictation)
      started(vm)

      assertEquals(DictationButtonState.Idle, content(vm).dictationButton)
      vm.onSheetEvent(PreviewSheetEvent.Dictation.Toggle)
      advanceUntilIdle()
      assertEquals(listOf("start"), dictation.commands)
      assertEquals(DictationButtonState.Recording, content(vm).dictationButton)

      vm.onSheetEvent(PreviewSheetEvent.Dictation.Toggle)
      advanceUntilIdle()
      assertEquals(listOf("start", "stop"), dictation.commands)
      assertEquals(DictationButtonState.Busy, content(vm).dictationButton)
    }

  @Test
  fun `recognized text fills an empty field and appends to a filled one`() =
    runTest(dispatcher) {
      val dictation = FakeDictation()
      val vm = viewModel(dictation = dictation)
      started(vm)

      vm.onSheetEvent(PreviewSheetEvent.Dictation.Toggle)
      advanceUntilIdle()
      dictation.publish(DictationState.Recognized("Less pressing"))
      advanceUntilIdle()
      assertEquals("Less pressing", content(vm).feedback)

      vm.onFeedbackChange("Less pressing   ")
      vm.onSheetEvent(PreviewSheetEvent.Dictation.Toggle)
      advanceUntilIdle()
      dictation.publish(DictationState.Recognized("and more back"))
      advanceUntilIdle()
      assertEquals("Less pressing and more back", content(vm).feedback)
      assertEquals(listOf("start", "reset", "start", "reset"), dictation.commands)
    }

  @Test
  fun `dictation failures and denied permission report the right message`() =
    runTest(dispatcher) {
      val cases =
        listOf<Pair<DictationFailure?, PreviewMessage>>(
          DictationFailure.Microphone to PreviewMessage.Microphone,
          DictationFailure.NoSpeech to PreviewMessage.NoSpeech,
          DictationFailure.Recognition to PreviewMessage.RecognitionFailed,
          null to PreviewMessage.Microphone,
        )
      cases.forEach { (reason, message) ->
        val dictation = FakeDictation()
        val vm = viewModel(dictation = dictation)
        started(vm)

        if (reason == null) {
          vm.onSheetEvent(PreviewSheetEvent.Dictation.PermissionDenied)
        } else {
          vm.onSheetEvent(PreviewSheetEvent.Dictation.Toggle)
          advanceUntilIdle()
          dictation.publish(DictationState.Failed(reason))
        }
        advanceUntilIdle()

        if (reason == null) {
          assertTrue(dictation.commands.isEmpty())
        } else {
          assertEquals(listOf("start", "reset"), dictation.commands)
        }
        vm.messageEvents.test {
          assertEquals(message, awaitItem())
          cancelAndIgnoreRemainingEvents()
        }
      }
    }

  @Test
  fun `missing model can be declined then downloaded with progress`() =
    runTest(dispatcher) {
      val dictation = FakeDictation()
      val models = FakeSpeechModels()
      val vm = viewModel(dictation = dictation, speechModels = models)
      started(vm)

      vm.onSheetEvent(PreviewSheetEvent.Dictation.Toggle)
      advanceUntilIdle()
      dictation.publish(DictationState.Failed(DictationFailure.ModelMissing))
      advanceUntilIdle()
      assertTrue(content(vm).modelDownloadDialog)
      assertEquals(listOf("start", "reset"), dictation.commands)
      assertEquals(0, models.downloads)

      vm.onSheetEvent(PreviewSheetEvent.Dictation.DismissDownload)
      advanceUntilIdle()
      assertFalse(content(vm).modelDownloadDialog)
      assertEquals(0, models.downloads)

      vm.onSheetEvent(PreviewSheetEvent.Dictation.Toggle)
      advanceUntilIdle()
      dictation.publish(DictationState.Failed(DictationFailure.ModelMissing))
      advanceUntilIdle()
      val commandsBeforeDownload = dictation.commands.toList()
      vm.onSheetEvent(PreviewSheetEvent.Dictation.Download)
      appDispatcher.scheduler.advanceUntilIdle()
      advanceUntilIdle()
      assertEquals(1, models.downloads)
      assertFalse(content(vm).modelDownloadDialog)

      models.publish(SpeechModelState.WaitingForConnection(167_000_000L))
      advanceUntilIdle()
      assertTrue(content(vm).modelWaiting)
      assertEquals(DictationButtonState.Idle, content(vm).dictationButton)

      models.publish(SpeechModelState.Downloading(45_000_000L, 167_000_000L))
      advanceUntilIdle()
      assertFalse(content(vm).modelWaiting)
      assertEquals(45 to 167, content(vm).modelDownloadMb)
      assertEquals(DictationButtonState.Busy, content(vm).dictationButton)

      models.publish(SpeechModelState.Ready(1L))
      advanceUntilIdle()
      assertNull(content(vm).modelDownloadMb)
      assertEquals(DictationButtonState.Idle, content(vm).dictationButton)
      assertEquals(commandsBeforeDownload, dictation.commands)
    }

  @Test
  fun `model download failure reports a retryable message`() =
    runTest(dispatcher) {
      val models = FakeSpeechModels()
      val vm = viewModel(speechModels = models)
      started(vm)

      vm.onSheetEvent(PreviewSheetEvent.Dictation.Download)
      appDispatcher.scheduler.advanceUntilIdle()
      models.publish(SpeechModelState.Failed(SpeechModelFailure.Network, 167_000_000L))
      advanceUntilIdle()

      assertNull(content(vm).modelDownloadMb)
      assertEquals(DictationButtonState.Idle, content(vm).dictationButton)
      vm.messageEvents.test {
        assertEquals(PreviewMessage.ModelDownloadFailed, awaitItem())
        cancelAndIgnoreRemainingEvents()
      }
      vm.onSheetEvent(PreviewSheetEvent.Dictation.Download)
      appDispatcher.scheduler.advanceUntilIdle()
      assertEquals(2, models.downloads)
    }

  @Test
  fun `leaving the screen cancels an active dictation`() =
    runTest(dispatcher) {
      val dictation = FakeDictation()
      val vm = viewModel(dictation = dictation)
      val store = ViewModelStore().apply { put("preview", vm) }
      advanceUntilIdle()

      vm.onSheetEvent(PreviewSheetEvent.Dictation.Toggle)
      store.clear()

      assertEquals(listOf("start", "cancel"), dictation.commands)
    }

  @Test
  fun `reworking cancels a recording and keeps dictation disabled until it finishes`() =
    runTest(dispatcher) {
      val dictation = FakeDictation()
      val reworker = GatedReworker()
      val vm = viewModel(dictation = dictation, reworker = reworker)
      started(vm)

      vm.onSheetEvent(PreviewSheetEvent.Dictation.Toggle)
      vm.onFeedbackChange("Less pressing")
      vm.rework()
      advanceUntilIdle()

      assertEquals(listOf("start", "cancel"), dictation.commands)
      assertEquals(DictationButtonState.Busy, content(vm).dictationButton)
      vm.onSheetEvent(PreviewSheetEvent.Dictation.Toggle)
      assertEquals(listOf("start", "cancel"), dictation.commands)

      reworker.gate.complete(Unit)
      advanceUntilIdle()
      assertEquals("", content(vm).feedback)
      assertEquals(DictationButtonState.Idle, content(vm).dictationButton)
    }

  private fun TestScope.started(viewModel: WorkoutPreviewViewModel) {
    viewModel.state.launchIn(backgroundScope)
    advanceUntilIdle()
  }

  private fun content(viewModel: WorkoutPreviewViewModel): PreviewUiState.Content =
    viewModel.state.value as PreviewUiState.Content

  private fun viewModel(
    dictation: FakeDictation = FakeDictation(),
    speechModels: FakeSpeechModels = FakeSpeechModels(),
    reworker: WorkoutReworker = PreviewVmFixtures.reworker,
  ): WorkoutPreviewViewModel =
    PreviewVmFixtures.viewModel(
      appScope = appScope,
      dictation = dictation,
      speechModels = speechModels,
      reworker = reworker,
    )
}

/** Holds a rework in flight so the button can be checked while the coach is working. */
private class GatedReworker : WorkoutReworker {
  val gate = CompletableDeferred<Unit>()

  override suspend fun rework(workoutId: String, feedback: String): ReworkOutcome {
    gate.await()
    return ReworkOutcome.Reworked
  }
}
