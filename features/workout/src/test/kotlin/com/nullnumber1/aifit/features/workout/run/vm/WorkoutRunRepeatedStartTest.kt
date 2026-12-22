package com.nullnumber1.aifit.features.workout.run.vm

import androidx.lifecycle.SavedStateHandle
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.timer.FinishReason
import com.nullnumber1.aifit.core.timer.TimerEngine
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.core.timer.runtime.WorkoutTimerController
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.AMRAP
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/**
 * Start and Restart after a finished timer (#621). As in the app, the timer applies a command after
 * the call returned and a record read suspends, so the old Finished status is still visible when
 * the new run begins. It must not be stored as the result of that run.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class WorkoutRunRepeatedStartTest {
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
  fun `a second run of a finished block stores its own rounds and time`() =
    runTest(dispatcher) {
      val workouts = FakeRunWorkouts(amrapRecord())
      val timer = DelayedTimer(this)
      val vm = viewModel(workouts, timer)
      advanceUntilIdle()

      start(vm)
      countRounds(vm, 2)
      timer.finishAt(83)
      advanceUntilIdle()
      assertEquals(listOf(2 to 83), drafts(workouts))

      start(vm)
      assertEquals(listOf(2 to 83), drafts(workouts))
      countRounds(vm, 4)
      timer.finishAt(120)
      advanceUntilIdle()

      assertEquals(listOf(2 to 83, 4 to 120), drafts(workouts))
    }

  @Test
  fun `a restarted workout stores nothing until its new run finishes`() =
    runTest(dispatcher) {
      val workouts = FakeRunWorkouts(amrapRecord())
      val timer = DelayedTimer(this)
      val vm = viewModel(workouts, timer)
      advanceUntilIdle()
      start(vm)
      countRounds(vm, 2)
      timer.finishAt(83)
      advanceUntilIdle()

      vm.onAdjustEvent(RunAdjustEvent.Restart)
      advanceUntilIdle()
      assertEquals(1, workouts.restartCalls)
      assertEquals(listOf(2 to 83), drafts(workouts))

      start(vm)
      countRounds(vm, 4)
      timer.finishAt(120)
      advanceUntilIdle()

      assertEquals(listOf(2 to 83, 4 to 120), drafts(workouts))
    }

  @Test
  fun `a run that finishes while the restart is written leaves no draft`() =
    runTest(dispatcher) {
      val gate = CompletableDeferred<Unit>()
      val base = FakeRunWorkouts(amrapRecord())
      val workouts =
        object : WorkoutRepository by base {
          override suspend fun restart(id: String) {
            gate.await()
            base.restart(id)
          }
        }
      val timer = DelayedTimer(this)
      val vm = viewModel(workouts, timer)
      advanceUntilIdle()
      start(vm)
      countRounds(vm, 2)

      vm.onAdjustEvent(RunAdjustEvent.Restart)
      runCurrent()
      timer.finishAt(83)
      advanceUntilIdle()
      gate.complete(Unit)
      advanceUntilIdle()

      assertEquals(1, base.restartCalls)
      assertEquals(emptyList(), drafts(base))
    }

  @Test
  fun `a finish reported repeatedly for one run writes one draft`() =
    runTest(dispatcher) {
      val workouts = FakeRunWorkouts(amrapRecord())
      val timer = DelayedTimer(this)
      val vm = viewModel(workouts, timer)
      advanceUntilIdle()
      start(vm)
      countRounds(vm, 2)

      listOf(FinishReason.Completed, FinishReason.Manual, FinishReason.TimeCap).forEach {
        timer.finishAt(83, it)
        advanceUntilIdle()
      }

      assertEquals(listOf(2 to 83), drafts(workouts))
    }

  @Test
  fun `a second run without counted rounds stores a real zero and its own time`() =
    runTest(dispatcher) {
      val workouts = FakeRunWorkouts(amrapRecord())
      val timer = DelayedTimer(this)
      val vm = viewModel(workouts, timer)
      advanceUntilIdle()
      start(vm)
      countRounds(vm, 2)
      timer.finishAt(83)
      advanceUntilIdle()

      start(vm)
      timer.finishAt(120)
      advanceUntilIdle()

      assertEquals(listOf(2 to 83, 0 to 120), drafts(workouts))
    }

  private fun viewModel(workouts: WorkoutRepository, timer: WorkoutTimerController) =
    WorkoutRunViewModel(
      RunVmFixtures.ID,
      SlowReads(workouts),
      PreviewVmFixtures.catalog,
      timer,
      SavedStateHandle(),
      text = { "Workout unavailable" },
      clock = FixedClock(),
      appScope = noOpAppScope,
    )

  private fun TestScope.start(vm: WorkoutRunViewModel) {
    vm.startPause()
    advanceUntilIdle()
  }

  private fun TestScope.countRounds(vm: WorkoutRunViewModel, count: Int) {
    repeat(count) {
      vm.roundTap()
      advanceUntilIdle()
    }
  }

  private fun drafts(workouts: FakeRunWorkouts) =
    workouts.timerDrafts.map {
      it.rounds to it.timeSec
    }

  /** The AMRAP is block 0, so Restart lands on the block whose timer finished. */
  private fun amrapRecord(): WorkoutRecord {
    val record = RunVmFixtures.record()
    return record.copy(plan = record.plan.copy(blocks = listOf(record.plan.blocks[AMRAP])))
  }
}

/** A record read suspends, as a database read does. */
private class SlowReads(private val base: WorkoutRepository) : WorkoutRepository by base {
  override fun observe(id: String): Flow<WorkoutRecord?> =
    base.observe(id).onEach {
      delay(1.milliseconds)
    }
}

/** Applies start and stop after the caller returned; every run gets its own start instant. */
private class DelayedTimer(
  private val scope: CoroutineScope,
  private val base: FakeTimer = FakeTimer(),
) : WorkoutTimerController by base {
  private var run = 0L

  override fun startBlock(
    workoutId: String,
    blockIndex: Int,
    format: BlockFormat,
    spec: TimerSpec,
  ) = later {
    run++
    base.emit(
      RunVmFixtures.status(
        blockIndex,
        TimerPhase.Work,
        remaining = 90.seconds,
        startedAtNanos = run,
      ),
    )
  }

  override fun stop() = later { base.stop() }

  fun finishAt(seconds: Int, reason: FinishReason = FinishReason.Completed) =
    base.emit(
      RunVmFixtures.status(
        0,
        TimerPhase.Finished,
        elapsed = TimerEngine.COUNTDOWN + seconds.seconds,
        finishReason = reason,
        startedAtNanos = run,
      ),
    )

  private fun later(command: () -> Unit) {
    scope.launch {
      delay(APPLY_DELAY_MS)
      command()
    }
  }

  private companion object {
    /** Longer than a record read, so a stale finish has time to be written. */
    const val APPLY_DELAY_MS = 20L
  }
}
