package com.nullnumber1.aifit.features.workout.run.vm

import androidx.lifecycle.SavedStateHandle
import com.nullnumber1.aifit.core.ai.usecase.ReworkOutcome
import com.nullnumber1.aifit.core.ai.usecase.WorkoutReworker
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutValidator
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.EditSource
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.timer.FinishReason
import com.nullnumber1.aifit.core.timer.TimerEngine
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.features.workout.log.MetconInputMode
import com.nullnumber1.aifit.features.workout.log.MetconResultState
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.AMRAP
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.FOR_TIME
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.STRENGTH
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.WARMUP
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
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
  fun `finishing a for_time block early prefills the elapsed time`() =
    runTest(dispatcher) {
      // The engine reports totalElapsed from the run start: the countdown plus 83 s of work.
      val sheet = finishForTimeEarlyAt(TimerEngine.COUNTDOWN + 83.seconds)

      assertEquals(MetconInputMode.Time, sheet.draft.mode)
      assertEquals(600, sheet.draft.timeCapSec)
      assertEquals(83, sheet.draft.timeSec)
      assertFalse(sheet.draft.cappedOut)
    }

  @Test
  fun `finishing a for_time block just before its cap stays below the cap`() =
    runTest(dispatcher) {
      val sheet = finishForTimeEarlyAt(TimerEngine.COUNTDOWN + 595.seconds)

      assertEquals(595, sheet.draft.timeSec)
      assertFalse(sheet.draft.cappedOut)
    }

  @Test
  fun `finishing a for_time block during the countdown offers no time`() =
    runTest(dispatcher) {
      val sheet = finishForTimeEarlyAt(4.seconds, TimerPhase.Countdown)

      assertEquals(0, sheet.draft.timeSec)
      assertFalse(sheet.draft.cappedOut)
    }

  @Test
  fun `a for_time result rounds elapsed time down`() =
    runTest(dispatcher) {
      val sheet = finishForTimeEarlyAt(TimerEngine.COUNTDOWN + 83.seconds + 900.milliseconds)

      assertEquals(83, sheet.draft.timeSec)
    }

  @Test
  fun `a for_time finish under the longest legal cap stays within the clock limit`() =
    runTest(dispatcher) {
      val legalCapSec = WorkoutValidator.Limits().maxBlockSeconds
      val plan =
        RunVmFixtures.plan.copy(
          blocks =
            RunVmFixtures.plan.blocks.mapIndexed { index, block ->
              if (index == FOR_TIME) {
                block.copy(timer = TimerSpec(null, legalCapSec, null, null, null, null))
              } else {
                block
              }
            },
        )
      val record =
        RunVmFixtures.record(completedBlocks = (0 until FOR_TIME).toSet()).copy(plan = plan)
      // Half a second before the cap: the latest moment an early finish can happen.
      val elapsed = TimerEngine.COUNTDOWN + legalCapSec.seconds - 500.milliseconds

      val sheet = finishForTimeEarlyAt(elapsed, record = record)

      assertEquals(MetconResultState.MAX_TIME_SEC, sheet.draft.timeSec)
      assertFalse(sheet.draft.cappedOut)
    }

  @Test
  fun `a for_time block at its cap prefills the cap and keeps capped out`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm = viewModelAt(FOR_TIME, timer)
      // A TimeCap finish measures the cap plus the start countdown, not just the cap.
      timer.emit(
        RunVmFixtures.status(
          FOR_TIME,
          TimerPhase.Finished,
          elapsed = TimerEngine.COUNTDOWN + 600.seconds,
          finishReason = FinishReason.TimeCap,
        ),
      )
      advanceUntilIdle()

      val sheet = assertIs<RunSheet.Metcon>(vm.sheet.value)
      assertEquals(MetconInputMode.Time, sheet.draft.mode)
      assertEquals(600, sheet.draft.timeSec)
      assertTrue(sheet.draft.cappedOut)
    }

  // Regression guard: this case passes both before and after the for_time prefill change.
  @Test
  fun `an amrap finish offers no time and keeps the counted rounds`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm = viewModelAt(AMRAP, timer)
      repeat(3) {
        vm.roundTap()
        advanceUntilIdle()
      }
      timer.emit(
        RunVmFixtures.status(
          AMRAP,
          TimerPhase.Finished,
          elapsed = 83.seconds,
          finishReason = FinishReason.Completed,
        ),
      )
      advanceUntilIdle()

      val sheet = assertIs<RunSheet.Metcon>(vm.sheet.value)
      assertEquals(MetconInputMode.RoundsAndReps, sheet.draft.mode)
      assertEquals(0, sheet.draft.timeSec)
      assertEquals(3, sheet.draft.rounds)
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

  @Test
  fun `a dismissed result is not offered again after an unrelated plan edit`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val base = FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP, STRENGTH)))
      val workouts = EditableRunWorkouts(base)
      val reworker = WorkoutReworker { id, feedback ->
        val before = checkNotNull(workouts.get(id)).plan
        val after = before.copy(blocks = before.blocks + before.blocks.last())
        workouts.applyEdit(id, Edit(FIXED_NOW, EditSource.AiFeedback, feedback, before, after))
        ReworkOutcome.Reworked
      }
      val vm = viewModel(base, timer, reworker)
      advanceUntilIdle()

      timer.emit(
        RunVmFixtures.status(AMRAP, TimerPhase.Finished, finishReason = FinishReason.Completed),
      )
      advanceUntilIdle()
      assertIs<RunSheet.Metcon>(vm.sheet.value)
      vm.onAdjustEvent(RunAdjustEvent.DismissSheet)
      advanceUntilIdle()
      assertNull(vm.sheet.value)

      // Appending a block changes the count but leaves the current block and its finished timer
      // alone: the already dismissed result must stay dismissed when the sheet closes.
      vm.onAdjustEvent(RunAdjustEvent.Open)
      advanceUntilIdle()
      vm.onAdjustEvent(RunAdjustEvent.FeedbackChange("append a block"))
      vm.onAdjustEvent(RunAdjustEvent.Rework)
      advanceUntilIdle()
      assertEquals(5, checkNotNull(base.flow.value).plan.blocks.size)
      assertNull(vm.sheet.value)

      vm.onAdjustEvent(RunAdjustEvent.OpenTimer(FOR_TIME))
      advanceUntilIdle()
      assertIs<RunSheet.TimerEdit>(vm.sheet.value)
      vm.onAdjustEvent(RunAdjustEvent.DismissSheet)
      advanceUntilIdle()
      assertNull(vm.sheet.value)
    }

  private suspend fun TestScope.finishForTimeEarlyAt(
    elapsed: Duration,
    phase: TimerPhase = TimerPhase.Work,
    record: WorkoutRecord = RunVmFixtures.record(completedBlocks = (0 until FOR_TIME).toSet()),
  ): RunSheet.Metcon {
    val timer = FakeTimer()
    val vm = viewModelAt(FOR_TIME, timer, record)
    timer.emit(RunVmFixtures.status(FOR_TIME, phase, elapsed = elapsed))
    advanceUntilIdle()

    vm.finishEarly()
    advanceUntilIdle()

    return assertIs<RunSheet.Metcon>(vm.sheet.value)
  }

  private fun TestScope.viewModelAt(
    block: Int,
    timer: FakeTimer = FakeTimer(),
    record: WorkoutRecord = RunVmFixtures.record(completedBlocks = (0 until block).toSet()),
  ): WorkoutRunViewModel {
    val vm = viewModel(FakeRunWorkouts(record), timer)
    advanceUntilIdle()
    return vm
  }

  private fun viewModel(
    workouts: FakeRunWorkouts,
    timer: FakeTimer = FakeTimer(),
    reworker: WorkoutReworker = RecordingReworker(),
  ) =
    WorkoutRunViewModel(
      RunVmFixtures.ID,
      EditableRunWorkouts(workouts),
      PreviewVmFixtures.catalog,
      timer,
      SavedStateHandle(),
      text = { OFFER_ERROR_TEXT },
      reworker = reworker,
      clock = FixedClock(),
      appScope = noOpAppScope,
    )
}
