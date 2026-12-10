package com.nullnumber1.aifit.features.workout.run.vm

import androidx.lifecycle.SavedStateHandle
import com.nullnumber1.aifit.core.timer.FinishReason
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.AMRAP
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.FOR_TIME
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.STRENGTH
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.WARMUP
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

private const val OFFER_ERROR_TEXT = "Workout unavailable"

/**
 * A metcon finish must not overwrite an open sheet, and closing that sheet must still offer the
 * result. Separate from [WorkoutRunViewModelTest] to keep both classes below the detekt limit.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class WorkoutRunMetconOfferTest {
  private val dispatcher = StandardTestDispatcher()

  @BeforeTest
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @AfterTest
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `a metcon finish with no sheet open opens the result immediately`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm = viewModelAt(AMRAP, timer)
      assertNull(vm.sheet.value)

      timer.emit(
        RunVmFixtures.status(AMRAP, TimerPhase.Finished, finishReason = FinishReason.Completed),
      )
      advanceUntilIdle()

      assertIs<RunSheet.Metcon>(vm.sheet.value)
    }

  @Test
  fun `a metcon finish under a timer sheet waits for the sheet to close`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm =
        viewModel(
          FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP, STRENGTH))),
          timer,
        )
      advanceUntilIdle()
      repeat(3) {
        vm.roundTap()
        advanceUntilIdle()
      }

      vm.onAdjustEvent(RunAdjustEvent.OpenTimer(FOR_TIME))
      advanceUntilIdle()
      val opened = assertIs<RunSheet.TimerEdit>(vm.sheet.value)
      assertEquals(FOR_TIME, opened.block)

      timer.emit(
        RunVmFixtures.status(AMRAP, TimerPhase.Finished, finishReason = FinishReason.Completed),
      )
      advanceUntilIdle()
      assertEquals(opened, vm.sheet.value)

      vm.onAdjustEvent(RunAdjustEvent.DismissSheet)
      advanceUntilIdle()
      val result = assertIs<RunSheet.Metcon>(vm.sheet.value)
      assertEquals(AMRAP, result.draft.blockIndex)
      assertEquals(3, result.draft.rounds)
    }

  @Test
  fun `saving an item under a finished metcon opens the result after the write`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val workouts =
        FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP, STRENGTH)))
      val vm = viewModel(workouts, timer)
      advanceUntilIdle()

      vm.onAdjustEvent(RunAdjustEvent.OpenItem(FOR_TIME, 0))
      advanceUntilIdle()
      assertIs<RunSheet.ItemEdit>(vm.sheet.value)

      timer.emit(
        RunVmFixtures.status(AMRAP, TimerPhase.Finished, finishReason = FinishReason.Completed),
      )
      advanceUntilIdle()
      assertIs<RunSheet.ItemEdit>(vm.sheet.value)

      val edited = RunVmFixtures.plan.blocks[FOR_TIME].items[0].copy(sets = 4)
      vm.onAdjustEvent(RunAdjustEvent.SaveItem(FOR_TIME, 0, edited))
      advanceUntilIdle()

      assertEquals(4, checkNotNull(workouts.flow.value).plan.blocks[FOR_TIME].items[0].sets)
      val result = assertIs<RunSheet.Metcon>(vm.sheet.value)
      assertEquals(AMRAP, result.draft.blockIndex)
    }

  @Test
  fun `a metcon finish under the exercise picker waits for dismissal`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm =
        viewModel(
          FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP, STRENGTH))),
          timer,
        )
      advanceUntilIdle()
      vm.onAdjustEvent(RunAdjustEvent.OpenPicker(FOR_TIME))
      advanceUntilIdle()
      assertIs<RunSheet.ExercisePicker>(vm.sheet.value)

      timer.emit(
        RunVmFixtures.status(AMRAP, TimerPhase.Finished, finishReason = FinishReason.Completed),
      )
      advanceUntilIdle()
      assertIs<RunSheet.ExercisePicker>(vm.sheet.value)

      vm.onAdjustEvent(RunAdjustEvent.DismissSheet)
      advanceUntilIdle()
      assertIs<RunSheet.Metcon>(vm.sheet.value)
    }

  @Test
  fun `a dismissed result is not offered again when another sheet closes`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm = viewModelAt(AMRAP, timer)
      timer.emit(
        RunVmFixtures.status(AMRAP, TimerPhase.Finished, finishReason = FinishReason.Completed),
      )
      advanceUntilIdle()
      assertIs<RunSheet.Metcon>(vm.sheet.value)

      vm.onAdjustEvent(RunAdjustEvent.DismissSheet)
      advanceUntilIdle()
      assertNull(vm.sheet.value)

      timer.emit(
        RunVmFixtures.status(AMRAP, TimerPhase.Finished, finishReason = FinishReason.Manual),
      )
      advanceUntilIdle()
      vm.onAdjustEvent(RunAdjustEvent.OpenTimer(FOR_TIME))
      advanceUntilIdle()
      assertIs<RunSheet.TimerEdit>(vm.sheet.value)
      vm.onAdjustEvent(RunAdjustEvent.DismissSheet)
      advanceUntilIdle()
      assertNull(vm.sheet.value)
    }

  private fun TestScope.viewModelAt(
    block: Int,
    timer: FakeTimer = FakeTimer(),
  ): WorkoutRunViewModel {
    val vm =
      viewModel(
        FakeRunWorkouts(RunVmFixtures.record(completedBlocks = (0 until block).toSet())),
        timer,
      )
    advanceUntilIdle()
    return vm
  }

  private fun viewModel(
    workouts: FakeRunWorkouts,
    timer: FakeTimer = FakeTimer(),
  ) =
    WorkoutRunViewModel(
      RunVmFixtures.ID,
      EditableRunWorkouts(workouts),
      PreviewVmFixtures.catalog,
      timer,
      SavedStateHandle(),
      text = { OFFER_ERROR_TEXT },
      reworker = RecordingReworker(),
      clock = FixedClock(),
      appScope = noOpAppScope,
    )
}
