package com.nullnumber1.aifit.features.workout.run.vm.acceptance

import androidx.lifecycle.SavedStateHandle
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.timer.FinishReason
import com.nullnumber1.aifit.core.timer.TimerEngine
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.core.timer.runtime.TimerStatus
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.run.ui.RunPhase
import com.nullnumber1.aifit.features.workout.run.ui.RunScreenState
import com.nullnumber1.aifit.features.workout.run.ui.RunUiState
import com.nullnumber1.aifit.features.workout.run.vm.EditableRunWorkouts
import com.nullnumber1.aifit.features.workout.run.vm.FakeRunWorkouts
import com.nullnumber1.aifit.features.workout.run.vm.FakeTimer
import com.nullnumber1.aifit.features.workout.run.vm.RunMapping
import com.nullnumber1.aifit.features.workout.run.vm.RunProgress
import com.nullnumber1.aifit.features.workout.run.vm.RunProgressStore
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures
import com.nullnumber1.aifit.features.workout.run.vm.SavedStateRunProgressStore
import com.nullnumber1.aifit.features.workout.run.vm.WorkoutRunViewModel
import com.nullnumber1.aifit.features.workout.run.vm.noOpAppScope
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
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
 * Acceptance for #684: a finished For Time block keeps the measured work time on the clock, the
 * same whole seconds the timer draft stores (F7). Every case drives the production mapping or the
 * production view model; nothing is asserted about the shape of the fix.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class ForTimeFinishedClockAcceptanceTest {
  private val dispatcher = StandardTestDispatcher()

  @BeforeTest
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @AfterTest
  fun tearDown() {
    Dispatchers.resetMain()
  }

  /** Criterion 1: a hand finish 21 s into work shows 21 s and stores the same 21 s. */
  @Test
  fun `for time finished by hand shows the work time and stores the same draft`() =
    runTest(dispatcher) {
      val workouts = forTimeWorkouts()
      val timer = FakeTimer()
      val vm = viewModel(timer, workouts)

      timer.emit(finished(TimerEngine.COUNTDOWN + 21.seconds))
      val clock = checkNotNull(screen(vm).timer)
      assertEquals(RunPhase.Finished, clock.phase)
      assertEquals(21.seconds, clock.remaining)
      assertTrue(clock.countUp, "a finished For Time clock counts elapsed time")
      val draft = workouts.timerDrafts.single()
      assertEquals(21, draft.timeSec)
      assertEquals(clock.remaining.inWholeSeconds.toInt(), draft.timeSec)
    }

  /** Criterion 2: at the cap the clock shows the cap; without a cap it shows the elapsed time. */
  @Test
  fun `for time at its cap shows the cap and an uncapped run shows elapsed`() {
    val capped =
      checkNotNull(
        RunMapping.timerUi(
          finished(TimerEngine.COUNTDOWN + CAP, reason = FinishReason.TimeCap),
          BlockFormat.ForTime,
          TimerSpec(null, CAP.inWholeSeconds.toInt(), null, null, null, null),
        ),
      )
    assertEquals(CAP, capped.remaining)
    assertTrue(capped.countUp)

    val uncapped =
      checkNotNull(
        RunMapping.timerUi(
          finished(TimerEngine.COUNTDOWN + 21.seconds),
          BlockFormat.ForTime,
          TimerSpec(null, null, null, null, null, null),
        ),
      )
    assertEquals(21.seconds, uncapped.remaining)
    assertTrue(uncapped.countUp)
  }

  /** Criterion 4: the ring stays full after the end and the workout estimate is unchanged. */
  @Test
  fun `a finished for time clock keeps a full ring and the workout estimate`() {
    val clock =
      checkNotNull(
        RunMapping.timerUi(
          finished(TimerEngine.COUNTDOWN + 21.seconds),
          BlockFormat.ForTime,
          forTimeSpec,
        ),
      )

    assertEquals(1f, clock.progress)
    val blocks = RunVmFixtures.plan.blocks
    val estimate = RunVmFixtures.plan.estimatedMinutes
    assertNotNull(RunMapping.remainingMinutes(blocks, RunVmFixtures.FOR_TIME, null, estimate))
    assertEquals(
      RunMapping.remainingMinutes(blocks, RunVmFixtures.FOR_TIME, null, estimate),
      RunMapping.remainingMinutes(blocks, RunVmFixtures.FOR_TIME, clock, estimate),
    )
  }

  /** Criterion 5: other formats keep their countdown clock in every phase. */
  @Test
  fun `amrap emom intervals and tabata keep their countdown in every phase`() {
    val formats =
      listOf(
        BlockFormat.Amrap,
        BlockFormat.Emom,
        BlockFormat.Intervals,
        BlockFormat.Tabata,
      )
    val phases =
      listOf(
        TimerPhase.Countdown to 10.seconds,
        TimerPhase.Work to 475.seconds,
        TimerPhase.Rest to 30.seconds,
        TimerPhase.Finished to Duration.ZERO,
      )
    formats.forEach { format ->
      phases.forEach { (phase, remaining) ->
        val clock =
          RunMapping.timerUi(
            RunVmFixtures.status(0, phase, elapsed = 125.seconds, remaining = remaining),
            format,
            mixedSpec,
          )
        val shown = assertNotNull(clock, "$format $phase")
        assertFalse(shown.countUp, "$format $phase must not count up")
        assertEquals(remaining, shown.remaining, "$format $phase")
      }
    }
  }

  /** Criterion 5: a rest between sets and a finished rest-only For Time run keep their clock. */
  @Test
  fun `a rest between sets and a finished rest-only for time run keep their clock`() {
    val runningRest =
      RunVmFixtures.status(0, TimerPhase.Rest, remaining = 30.seconds, restOnly = true)
    val restClock = checkNotNull(RunMapping.timerUi(runningRest, BlockFormat.Sets, mixedSpec))
    assertEquals(RunPhase.Rest, restClock.phase)
    assertEquals(30.seconds, restClock.remaining)
    assertFalse(restClock.countUp)

    TimerPhase.entries.forEach { phase ->
      val status = RunVmFixtures.status(0, phase, remaining = 30.seconds)
      assertNull(RunMapping.timerUi(status, BlockFormat.Sets, mixedSpec), "sets $phase")
    }
    val finishedRest =
      runningRest.copy(
        state = runningRest.state.copy(phase = TimerPhase.Finished, phaseRemaining = Duration.ZERO),
      )
    assertNull(RunMapping.timerUi(finishedRest, BlockFormat.Sets, mixedSpec))

    // A rest-only timer of a For Time block is not a result: its finished state is unchanged.
    val forTimeRest =
      checkNotNull(
        RunMapping.timerUi(
          finished(TimerEngine.COUNTDOWN + 21.seconds, restOnly = true),
          BlockFormat.ForTime,
          forTimeSpec,
        ),
      )
    assertEquals(Duration.ZERO, forTimeRest.remaining)
    assertFalse(forTimeRest.countUp)
  }

  /** Criterion 6: Ready shows the whole cap and the initial countdown still runs down. */
  @Test
  fun `the ready clock shows the whole cap and the countdown runs down`() {
    val ready = checkNotNull(RunMapping.timerUi(null, BlockFormat.ForTime, forTimeSpec))
    assertEquals(RunPhase.Ready, ready.phase)
    assertEquals(CAP, ready.remaining)
    assertFalse(ready.countUp)

    val countdown =
      checkNotNull(
        RunMapping.timerUi(
          RunVmFixtures.status(
            RunVmFixtures.FOR_TIME,
            TimerPhase.Countdown,
            elapsed = 4.seconds,
            remaining = 6.seconds,
          ),
          BlockFormat.ForTime,
          forTimeSpec,
        ),
      )
    assertEquals(RunPhase.Countdown, countdown.phase)
    assertEquals(6.seconds, countdown.remaining)
    assertFalse(countdown.countUp)
  }

  /** Break scenario 5: a finish during the initial countdown shows zero, not a negative time. */
  @Test
  fun `for time finished during the initial countdown shows zero`() {
    val clock =
      checkNotNull(
        RunMapping.timerUi(finished(5.seconds), BlockFormat.ForTime, forTimeSpec),
      )

    assertEquals(Duration.ZERO, clock.remaining)
  }

  /** Break scenario 5: a new start after the end shows a fresh countdown, not the old time. */
  @Test
  fun `a new start after the end shows the countdown instead of the old time`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm = viewModel(timer, forTimeWorkouts())
      timer.emit(finished(TimerEngine.COUNTDOWN + 21.seconds))
      assertEquals(21.seconds, screen(vm).timer?.remaining)

      vm.startPause()
      val clock = checkNotNull(screen(vm).timer)
      assertEquals(RunPhase.Countdown, clock.phase)
      assertEquals(10.seconds, clock.remaining)
      assertFalse(clock.countUp)
    }

  /** Break scenario 1: coming back while the finished timer is kept shows the same time. */
  @Test
  fun `coming back to the run screen keeps the finished time`() =
    runTest(dispatcher) {
      val workouts = forTimeWorkouts()
      val timer = FakeTimer()
      val progress = MemoryProgressStore()
      val first = viewModel(timer, workouts, progress = progress)
      timer.emit(finished(TimerEngine.COUNTDOWN + 21.seconds))
      val shown = checkNotNull(screen(first).timer).remaining
      assertEquals(21.seconds, shown)

      val second = viewModel(timer, workouts, progress = progress)
      val again = checkNotNull(screen(second).timer)
      assertEquals(shown, again.remaining)
      assertTrue(again.countUp)
      assertEquals(1, workouts.timerDrafts.size)
    }

  /**
   * Break scenario 2: process death restores the finished timer and the clock matches the draft.
   */
  @Test
  fun `after process death the finished clock matches the stored draft`() =
    runTest(dispatcher) {
      val workouts = forTimeWorkouts()
      val saved = SavedStateHandle()
      val timer = FakeTimer()
      val first = viewModel(timer, workouts, saved)
      val finish = finished(TimerEngine.COUNTDOWN + 21.seconds)
      timer.emit(finish)
      screen(first)
      val draft = workouts.timerDrafts.single()
      assertEquals(21, draft.timeSec)

      // Process death restores the timer snapshot and the saved state of the navigation entry.
      val restored = SavedStateHandle(saved.keys().associateWith { saved.get<Any>(it) })
      val second = viewModel(FakeTimer(finish), workouts, restored)
      val clock = checkNotNull(screen(second).timer)
      assertEquals(checkNotNull(draft.timeSec).seconds, clock.remaining)
      assertTrue(clock.countUp)
      assertEquals(1, workouts.timerDrafts.size)
    }

  /** Break scenario 4: a repeated finish event keeps the frozen time on the clock and one draft. */
  @Test
  fun `a repeated finish event keeps the first time on the clock and in the draft`() =
    runTest(dispatcher) {
      val workouts = forTimeWorkouts()
      val timer = FakeTimer()
      val vm = viewModel(timer, workouts)
      val finish = finished(TimerEngine.COUNTDOWN + 21.seconds)

      timer.emit(finish)
      screen(vm)
      // The timer is terminal: a second finish repeats the same frozen measurement.
      timer.emit(finish.copy(chronometerBase = Instant.fromEpochMilliseconds(1_000)))
      val clock = checkNotNull(screen(vm).timer)

      assertEquals(21.seconds, clock.remaining)
      assertEquals(21, workouts.timerDrafts.single().timeSec)
    }

  private fun TestScope.screen(vm: WorkoutRunViewModel): RunUiState {
    val collector = launch { vm.state.collect {} }
    advanceUntilIdle()
    collector.cancel()
    return assertIs<RunScreenState.Ready>(vm.state.value).run
  }

  private fun viewModel(
    timer: FakeTimer,
    workouts: FakeRunWorkouts = forTimeWorkouts(),
    saved: SavedStateHandle = SavedStateHandle(),
    progress: RunProgressStore = SavedStateRunProgressStore(saved, RunVmFixtures.ID),
  ) =
    WorkoutRunViewModel(
      RunVmFixtures.ID,
      EditableRunWorkouts(workouts),
      PreviewVmFixtures.catalog,
      timer,
      saved,
      text = { "Workout unavailable" },
      appScope = noOpAppScope,
      runProgress = progress,
    )

  private fun forTimeWorkouts() =
    FakeRunWorkouts(
      RunVmFixtures.record(completedBlocks = (0 until RunVmFixtures.FOR_TIME).toSet()),
    )

  private fun finished(
    totalElapsed: Duration,
    reason: FinishReason = FinishReason.Manual,
    restOnly: Boolean = false,
  ): TimerStatus =
    RunVmFixtures.status(
      RunVmFixtures.FOR_TIME,
      TimerPhase.Finished,
      elapsed = totalElapsed,
      remaining = Duration.ZERO,
      restOnly = restOnly,
      finishReason = reason,
      startedAtNanos = RUN_STARTED_AT,
    )

  private companion object {
    val CAP = 600.seconds
    val forTimeSpec = TimerSpec(null, CAP.inWholeSeconds.toInt(), null, null, null, null)
    val mixedSpec = TimerSpec(600, 600, 60, 20, 10, 8)
    const val RUN_STARTED_AT = 5_000L
  }
}

/**
 * Saved progress of a host whose timer outlives the run screen, as after going back and returning.
 */
private class MemoryProgressStore : RunProgressStore {
  private var progress: RunProgress? = null

  override fun load(): RunProgress? = progress

  override fun save(progress: RunProgress) {
    this.progress = progress
  }
}
