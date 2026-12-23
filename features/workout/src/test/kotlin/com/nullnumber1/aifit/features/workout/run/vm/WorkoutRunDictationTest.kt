package com.nullnumber1.aifit.features.workout.run.vm

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import app.cash.turbine.test
import com.nullnumber1.aifit.core.ai.usecase.ReworkOutcome
import com.nullnumber1.aifit.core.ai.usecase.WorkoutReworker
import com.nullnumber1.aifit.core.speech.Dictation
import com.nullnumber1.aifit.core.speech.DictationFailure
import com.nullnumber1.aifit.core.speech.DictationOwner
import com.nullnumber1.aifit.core.speech.DictationState
import com.nullnumber1.aifit.core.speech.SpeechModelManager
import com.nullnumber1.aifit.core.speech.SpeechModelState
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.features.workout.preview.PreviewMessage
import com.nullnumber1.aifit.features.workout.preview.vm.FakeDictation
import com.nullnumber1.aifit.features.workout.preview.vm.FakeSpeechModels
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustEvent.Dictation.DismissDownload
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustEvent.Dictation.Download
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustEvent.Dictation.PermissionDenied
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustEvent.Dictation.Toggle
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustEvent.Dismiss
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustEvent.FeedbackChange
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustEvent.Open
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustEvent.Rework
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/**
 * Dictation of the in-run Adjust feedback line: the preview flow reused on the run screen (F11).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutRunDictationTest {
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
  fun `without a dictation engine the Adjust draft has no button and ignores a toggle`() =
    runTest(dispatcher) {
      val vm = viewModel()
      vm.onAdjustEvent(Open)
      advanceUntilIdle()

      assertNull(draft(vm).dictationButton)
      vm.onAdjustEvent(Toggle)
      advanceUntilIdle()
      assertNull(vm.adjust.value?.dictationButton)
    }

  @Test
  fun `recognized text fills an empty field and appends to a filled one`() =
    runTest(dispatcher) {
      val dictation = FakeDictation()
      val vm = viewModel(dictation = dictation)
      opened(vm)

      // Only our own recording yields text; a result must be claimed first (F11).
      vm.onAdjustEvent(Toggle)
      advanceUntilIdle()
      dictation.publish(DictationState.Recognized("плечо ноет"))
      advanceUntilIdle()
      assertEquals("плечо ноет", draft(vm).feedback)

      vm.onAdjustEvent(FeedbackChange("жимы"))
      vm.onAdjustEvent(Toggle)
      advanceUntilIdle()
      dictation.publish(DictationState.Recognized("плечо ноет"))
      advanceUntilIdle()
      assertEquals("жимы плечо ноет", draft(vm).feedback)
      assertEquals(listOf("start", "reset", "start", "reset"), dictation.commands)
    }

  @Test
  fun `missing model opens the download dialog and Download downloads once`() =
    runTest(dispatcher) {
      val dictation = FakeDictation()
      val models = FakeSpeechModels()
      val vm = viewModel(dictation = dictation, speechModels = models)
      opened(vm)

      vm.onAdjustEvent(Toggle)
      advanceUntilIdle()
      dictation.publish(DictationState.Failed(DictationFailure.ModelMissing))
      advanceUntilIdle()
      assertTrue(draft(vm).modelDownloadDialog)
      assertEquals(0, models.downloads)

      vm.onAdjustEvent(DismissDownload)
      advanceUntilIdle()
      assertFalse(draft(vm).modelDownloadDialog)
      assertEquals(0, models.downloads)

      vm.onAdjustEvent(Toggle)
      advanceUntilIdle()
      dictation.publish(DictationState.Failed(DictationFailure.ModelMissing))
      advanceUntilIdle()
      vm.onAdjustEvent(Download)
      appDispatcher.scheduler.advanceUntilIdle()
      advanceUntilIdle()
      assertEquals(1, models.downloads)
      assertFalse(draft(vm).modelDownloadDialog)
    }

  @Test
  fun `a download without a connection is shown as waiting in the draft`() =
    runTest(dispatcher) {
      val models = FakeSpeechModels()
      val vm = viewModel(dictation = FakeDictation(), speechModels = models)
      opened(vm)

      models.publish(SpeechModelState.WaitingForConnection(167_000_000L))
      advanceUntilIdle()
      assertTrue(draft(vm).modelWaiting)
      assertEquals(DictationButtonState.Idle, draft(vm).dictationButton)

      models.publish(SpeechModelState.Downloading(45_000_000L, 167_000_000L))
      advanceUntilIdle()
      assertFalse(draft(vm).modelWaiting)
      assertEquals(45 to 167, draft(vm).modelDownloadMb)
    }

  @Test
  fun `reworking keeps the button busy and ignores a toggle`() =
    runTest(dispatcher) {
      val dictation = FakeDictation()
      val reworker = GatedReworker()
      val vm = viewModel(dictation = dictation, reworker = reworker)
      opened(vm)

      vm.onAdjustEvent(Toggle)
      advanceUntilIdle()
      assertEquals(DictationButtonState.Recording, draft(vm).dictationButton)

      vm.onAdjustEvent(FeedbackChange("плечо ноет"))
      vm.onAdjustEvent(Rework)
      advanceUntilIdle()
      assertEquals(listOf("start", "cancel"), dictation.commands)
      assertEquals(DictationButtonState.Busy, draft(vm).dictationButton)

      vm.onAdjustEvent(Toggle)
      advanceUntilIdle()
      assertEquals(listOf("start", "cancel"), dictation.commands)

      reworker.gate.complete(Unit)
      advanceUntilIdle()
      assertNull(vm.adjust.value)
    }

  @Test
  fun `closing the Adjust sheet cancels an active recording`() =
    runTest(dispatcher) {
      val dictation = FakeDictation()
      val vm = viewModel(dictation = dictation)
      opened(vm)

      vm.onAdjustEvent(Toggle)
      advanceUntilIdle()
      assertEquals(listOf("start"), dictation.commands)

      vm.onAdjustEvent(Dismiss)
      advanceUntilIdle()
      assertEquals(listOf("start", "cancel"), dictation.commands)
      assertNull(vm.adjust.value)
    }

  @Test
  fun `denied permission and failed recognition report one-shot messages`() =
    runTest(dispatcher) {
      val dictation = FakeDictation()
      val vm = viewModel(dictation = dictation)
      opened(vm)

      vm.onAdjustEvent(PermissionDenied)
      advanceUntilIdle()
      vm.messageEvents.test {
        assertEquals(PreviewMessage.Microphone, awaitItem())
        cancelAndIgnoreRemainingEvents()
      }

      vm.onAdjustEvent(Toggle)
      advanceUntilIdle()
      dictation.publish(DictationState.Failed(DictationFailure.Recognition))
      advanceUntilIdle()
      vm.messageEvents.test {
        assertEquals(PreviewMessage.RecognitionFailed, awaitItem())
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `a foreign recording never reaches the draft and keeps the button busy`() =
    runTest(dispatcher) {
      val dictation = FakeDictation()
      val vm = viewModel(dictation = dictation)
      opened(vm)

      val foreign = DictationOwner(dictation)
      foreign.start()
      advanceUntilIdle()
      assertEquals(listOf("start"), dictation.commands)
      assertEquals(DictationButtonState.Busy, draft(vm).dictationButton)

      dictation.publish(DictationState.Recognized("чужая запись"))
      advanceUntilIdle()
      assertEquals("", draft(vm).feedback)
      assertEquals(listOf("start"), dictation.commands)
      vm.messageEvents.test { expectNoEvents() }
    }

  @Test
  fun `closing the sheet or clearing the ViewModel leaves a foreign recording running`() =
    runTest(dispatcher) {
      val dictation = FakeDictation()
      val vm = viewModel(dictation = dictation)
      opened(vm)
      val foreign = DictationOwner(dictation)
      foreign.start()
      advanceUntilIdle()

      vm.onAdjustEvent(Dismiss)
      advanceUntilIdle()
      assertEquals(listOf("start"), dictation.commands)

      val store = ViewModelStore().apply { put("run", vm) }
      store.clear()
      advanceUntilIdle()
      assertEquals(listOf("start"), dictation.commands)

      // The owner that started it can still consume its own result.
      dictation.publish(DictationState.Recognized("чужой текст"))
      advanceUntilIdle()
      foreign.consume()
      assertEquals(listOf("start", "reset"), dictation.commands)
    }

  @Test
  fun `a model download started in the sheet survives ViewModel clearing`() =
    runTest(dispatcher) {
      val models = GatedSpeechModels()
      val vm = viewModel(speechModels = models)
      opened(vm)

      vm.onAdjustEvent(Download)
      appDispatcher.scheduler.advanceUntilIdle()
      assertEquals(0, models.downloads)

      val store = ViewModelStore().apply { put("run", vm) }
      store.clear()
      advanceUntilIdle()

      models.gate.complete(Unit)
      appDispatcher.scheduler.advanceUntilIdle()
      assertEquals(1, models.downloads)
    }

  private fun TestScope.opened(vm: WorkoutRunViewModel) {
    vm.onAdjustEvent(Open)
    advanceUntilIdle()
  }

  private fun draft(vm: WorkoutRunViewModel): RunAdjustments = assertNotNull(vm.adjust.value)

  private fun viewModel(
    dictation: Dictation? = null,
    speechModels: SpeechModelManager? = null,
    reworker: WorkoutReworker = RecordingReworker(),
  ) =
    WorkoutRunViewModel(
      RunVmFixtures.ID,
      FakeRunWorkouts(RunVmFixtures.record()),
      PreviewVmFixtures.catalog,
      FakeTimer(),
      SavedStateHandle(),
      { "Workout unavailable" },
      reworker,
      FixedClock(),
      dictation = dictation,
      speechModels = speechModels,
      appScope = appScope,
    )
}

/** A download blocked until the test releases it, so clearing the ViewModel can be observed. */
private class GatedSpeechModels : SpeechModelManager {
  val gate = CompletableDeferred<Unit>()
  var downloads = 0
    private set

  private val mutable =
    MutableStateFlow<SpeechModelState>(SpeechModelState.NotInstalled(167_000_000L))
  override val state = mutable.asStateFlow()

  override suspend fun download() {
    gate.await()
    downloads++
  }

  override suspend fun delete() {
    mutable.value = SpeechModelState.NotInstalled(167_000_000L)
  }
}

/** Holds a rework in flight so the button can be checked while the coach is working. */
private class GatedReworker : WorkoutReworker {
  val gate = CompletableDeferred<Unit>()

  override suspend fun rework(workoutId: String, feedback: String): ReworkOutcome {
    gate.await()
    return ReworkOutcome.Reworked
  }
}
