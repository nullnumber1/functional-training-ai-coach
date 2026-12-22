package com.nullnumber1.aifit.features.workout.run.vm

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.nullnumber1.aifit.core.ai.usecase.WorkoutReworker
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.history.FactSource
import com.nullnumber1.aifit.core.timer.FinishReason
import com.nullnumber1.aifit.core.timer.TimerEngine
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.run.ui.RunScreenState
import com.nullnumber1.aifit.features.workout.run.ui.TimerUi
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.AMRAP
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.FOR_TIME
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.STRENGTH
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.WARMUP
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/**
 * A finished timer is kept as a draft of the block (F7, F19). The run screen never offers a result
 * editor: its facts are written after the workout by the debrief.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class WorkoutRunTimerDraftTest {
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
  fun `an amrap finish saves the counted rounds and opens no sheet`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val workouts =
        FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP, STRENGTH)))
      val vm = viewModel(workouts, timer)
      advanceUntilIdle()
      timer.emit(RunVmFixtures.status(AMRAP, TimerPhase.Work, remaining = 90.seconds))
      advanceUntilIdle()
      repeat(3) {
        vm.roundTap()
        advanceUntilIdle()
      }

      vm.sheet.test {
        assertNull(awaitItem())
        timer.emit(
          RunVmFixtures.status(
            AMRAP,
            TimerPhase.Finished,
            elapsed = TimerEngine.COUNTDOWN + 83.seconds,
            finishReason = FinishReason.Completed,
          ),
        )
        advanceUntilIdle()
        expectNoEvents()
      }

      val draft = workouts.timerDrafts.single()
      assertEquals(AMRAP, draft.blockIndex)
      assertEquals(3, draft.rounds)
      assertEquals(83, draft.timeSec)
      assertFalse(draft.cappedOut)
      assertEquals(FactSource.Timer, draft.source)
      assertTrue(workouts.completedWrites.isEmpty())
    }

  @Test
  fun `a for_time finish at its cap saves the measured cap as a capped draft`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val workouts =
        FakeRunWorkouts(RunVmFixtures.record(completedBlocks = (0 until FOR_TIME).toSet()))
      val vm = viewModel(workouts, timer)
      advanceUntilIdle()

      timer.emit(
        RunVmFixtures.status(
          FOR_TIME,
          TimerPhase.Finished,
          elapsed = TimerEngine.COUNTDOWN + 600.seconds,
          finishReason = FinishReason.TimeCap,
        ),
      )
      advanceUntilIdle()

      val draft = workouts.timerDrafts.single()
      assertEquals(FOR_TIME, draft.blockIndex)
      assertEquals(600, draft.timeSec)
      assertTrue(draft.cappedOut)
      assertNull(vm.sheet.value)
    }

  @Test
  fun `a timed non-metcon block also saves its measured time`() =
    runTest(dispatcher) {
      val template = RunVmFixtures.plan.blocks[0]
      val timed =
        RunVmFixtures.record()
          .copy(
            plan =
              RunVmFixtures.plan.copy(
                blocks =
                  listOf(
                    template.copy(
                      kind = BlockKind.Warmup,
                      format = BlockFormat.Intervals,
                      timer = TimerSpec(null, null, null, null, null, 4),
                    ),
                  ),
              ),
          )
      val workouts = FakeRunWorkouts(timed)
      val timer = FakeTimer()
      val vm = viewModel(workouts, timer)
      advanceUntilIdle()

      timer.emit(
        RunVmFixtures.status(
          0,
          TimerPhase.Finished,
          elapsed = TimerEngine.COUNTDOWN + 95.seconds,
          finishReason = FinishReason.Completed,
        ),
      )
      advanceUntilIdle()

      val draft = workouts.timerDrafts.single()
      assertEquals(0, draft.blockIndex)
      assertNull(draft.rounds)
      assertEquals(95, draft.timeSec)
      assertNull(vm.sheet.value)
    }

  @Test
  fun `a repeated finish writes only one draft`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val workouts =
        FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP, STRENGTH)))
      val vm = viewModel(workouts, timer)
      advanceUntilIdle()

      listOf(FinishReason.Completed, FinishReason.Manual, FinishReason.TimeCap).forEach { reason ->
        timer.emit(
          RunVmFixtures.status(AMRAP, TimerPhase.Finished, finishReason = reason),
        )
        advanceUntilIdle()
      }

      assertEquals(1, workouts.timerDrafts.size)
      assertTrue(workouts.completedWrites.isEmpty())
      assertNull(vm.sheet.value)
    }

  @Test
  fun `a finished for time clock keeps the same measured seconds as the draft`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val workouts =
        FakeRunWorkouts(RunVmFixtures.record(completedBlocks = (0 until FOR_TIME).toSet()))
      val vm = viewModel(workouts, timer)
      advanceUntilIdle()

      val finish =
        RunVmFixtures.status(
          FOR_TIME,
          TimerPhase.Finished,
          elapsed = TimerEngine.COUNTDOWN + 21.seconds,
          finishReason = FinishReason.Manual,
          startedAtNanos = 5_000L,
        )
      timer.emit(finish)
      advanceUntilIdle()

      val clock = checkNotNull(screen(vm))
      assertEquals(21.seconds, clock.remaining)
      assertTrue(clock.countUp)
      assertEquals(1f, clock.progress)
      assertEquals(clock.remaining.inWholeSeconds.toInt(), workouts.timerDrafts.single().timeSec)

      // A repeated finish event does not change the clock or write a second draft.
      timer.emit(finish.copy(chronometerBase = Instant.fromEpochMilliseconds(1_000L)))
      advanceUntilIdle()
      assertEquals(21.seconds, checkNotNull(screen(vm)).remaining)
      assertEquals(1, workouts.timerDrafts.size)
    }

  @Test
  fun `a for time finish during the countdown shows zero on the clock and in the draft`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val workouts =
        FakeRunWorkouts(RunVmFixtures.record(completedBlocks = (0 until FOR_TIME).toSet()))
      val vm = viewModel(workouts, timer)
      advanceUntilIdle()

      timer.emit(
        RunVmFixtures.status(
          FOR_TIME,
          TimerPhase.Finished,
          elapsed = 5.seconds,
          startedAtNanos = 5_000L,
        ),
      )
      advanceUntilIdle()

      assertEquals(0.seconds, checkNotNull(screen(vm)).remaining)
      assertEquals(0, workouts.timerDrafts.single().timeSec)
    }

  private fun TestScope.screen(vm: WorkoutRunViewModel): TimerUi? {
    val collector = launch { vm.state.collect {} }
    advanceUntilIdle()
    collector.cancel()
    return (vm.state.value as? RunScreenState.Ready)?.run?.timer
  }

  private fun viewModel(workouts: FakeRunWorkouts, timer: FakeTimer) =
    WorkoutRunViewModel(
      RunVmFixtures.ID,
      EditableRunWorkouts(workouts),
      PreviewVmFixtures.catalog,
      timer,
      SavedStateHandle(),
      text = { "Workout unavailable" },
      reworker =
        WorkoutReworker { _, _ ->
          com.nullnumber1.aifit.core.ai.usecase.ReworkOutcome.NotConfigured
        },
      clock = FixedClock(),
      appScope = noOpAppScope,
    )
}
