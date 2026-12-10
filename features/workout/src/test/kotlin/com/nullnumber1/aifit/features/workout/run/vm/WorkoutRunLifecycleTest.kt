package com.nullnumber1.aifit.features.workout.run.vm

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.timer.active.TimerSnapshot
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.run.ui.RunScreenState
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.AMRAP
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.STRENGTH
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.WARMUP
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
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
 * Header menu actions (#372), in a separate class to keep the main VM test within detekt's limit.
 *
 * Mutation checks: removing `restart`, `start`, `timer.stop`, `timer.clearSnapshot`, `cancel`, the
 * navigation event, `currentBlock = 0`, `setRounds(0, 0)` or the metcon-offered reset fails the
 * corresponding test. The saved rounds are pinned to AMRAP so init cannot reset them before restart
 * runs; otherwise the rounds-reset call is not exercised at all.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutRunLifecycleTest {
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
  fun `restart clears facts and counters, stops the timer and drops the snapshot`() =
    runTest(dispatcher) {
      val workouts =
        FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP, STRENGTH)))
      val timer = FakeTimer()
      // Pin the saved rounds to AMRAP so init does not reset them; only restart may clear them.
      val saved =
        SavedStateHandle(
          mapOf(
            "run_rounds" to 4,
            "run_rounds_block" to AMRAP,
            "run_metcon_offered" to AMRAP,
          ),
        )
      val vm = viewModel(workouts, timer, saved)
      advanceUntilIdle()
      timer.snapshots.save(snapshot())
      assertEquals(AMRAP, blockOf(vm))

      vm.onAdjustEvent(RunAdjustEvent.Restart)
      advanceUntilIdle()

      assertEquals(1, workouts.restartCalls)
      // Generated must become in progress again, otherwise no fact can be logged on the new run.
      assertEquals(1, workouts.startCalls)
      assertTrue("stop" in timer.calls)
      assertTrue("clearSnapshot" in timer.calls)
      assertNull(timer.snapshots.load())
      assertEquals(WARMUP, blockOf(vm))
      assertEquals(0, saved.get<Int>("run_rounds"))
      assertEquals(WARMUP, saved.get<Int>("run_rounds_block"))
      assertNull(saved.get<Int>("run_metcon_offered"))
      assertEquals(WorkoutStatus.InProgress, workouts.flow.value?.status)
    }

  @Test
  fun `cancel stops the timer, drops the snapshot and navigates`() =
    runTest(dispatcher) {
      val workouts = FakeRunWorkouts(RunVmFixtures.record())
      val timer = FakeTimer()
      val vm = viewModel(workouts, timer)
      advanceUntilIdle()
      timer.snapshots.save(snapshot())

      vm.events.test {
        vm.onAdjustEvent(RunAdjustEvent.CancelWorkout)
        advanceUntilIdle()
        assertEquals(RunEvent.OpenSummary(RunVmFixtures.ID), awaitItem())
        cancelAndIgnoreRemainingEvents()
      }

      assertEquals(1, workouts.cancelCalls)
      assertEquals(WorkoutStatus.Cancelled, workouts.flow.value?.status)
      assertTrue("stop" in timer.calls)
      assertTrue("clearSnapshot" in timer.calls)
      assertNull(timer.snapshots.load())
    }

  private fun viewModel(
    workouts: FakeRunWorkouts,
    timer: FakeTimer,
    saved: SavedStateHandle = SavedStateHandle(),
  ) =
    WorkoutRunViewModel(
      RunVmFixtures.ID,
      workouts,
      PreviewVmFixtures.catalog,
      timer,
      saved,
      text = { "Workout unavailable" },
      appScope = noOpAppScope,
    )

  private fun TestScope.blockOf(vm: WorkoutRunViewModel): Int {
    val collector = launch { vm.state.collect {} }
    advanceUntilIdle()
    collector.cancel()
    return (vm.state.value as RunScreenState.Ready).run.blockIndex
  }

  private fun snapshot() =
    TimerSnapshot(
      workoutId = RunVmFixtures.ID,
      blockIndex = AMRAP,
      format = BlockFormat.Amrap,
      spec = TimerSpec(300, null, null, null, null, null),
      restOnly = false,
      startedAtNanos = 1_000_000_000L,
      pausedTotalNanos = 0L,
      pausedAtNanos = null,
      skippedNanos = 0L,
      finishedAtNanos = null,
      signalledUntilNanos = 0L,
    )
}
