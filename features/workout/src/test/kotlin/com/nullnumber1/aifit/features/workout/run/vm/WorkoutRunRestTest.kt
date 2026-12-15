package com.nullnumber1.aifit.features.workout.run.vm

import androidx.lifecycle.SavedStateHandle
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.run.ui.RunScreenState
import com.nullnumber1.aifit.features.workout.run.ui.RunUiState
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.REST_SEC
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.STRENGTH
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.WARMUP
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** The Rest action uses the item's prescribed rest and never writes a fact (F8). */
@OptIn(ExperimentalCoroutinesApi::class)
internal class WorkoutRunRestTest {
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
  fun `rest starts the item's rest through the timer and stores no fact`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val workouts = FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP)))
      val vm = viewModel(workouts, timer)
      val run = ready(vm)
      assertEquals(REST_SEC, run.restSec)

      vm.onAdjustEvent(RunAdjustEvent.Rest)
      advanceUntilIdle()

      assertEquals(listOf("startRest $STRENGTH $REST_SEC"), timer.calls)
      assertEquals(emptyList<SetLog>(), workouts.setWrites)
    }

  @Test
  fun `a second rest tap while a rest runs is ignored`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm =
        viewModel(FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP))), timer)
      ready(vm)

      vm.onAdjustEvent(RunAdjustEvent.Rest)
      advanceUntilIdle()
      vm.onAdjustEvent(RunAdjustEvent.Rest)
      advanceUntilIdle()

      assertEquals(listOf("startRest $STRENGTH $REST_SEC"), timer.calls)
    }

  @Test
  fun `an item prescribed without rest cannot start a rest`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val base = RunVmFixtures.record(completedBlocks = setOf(WARMUP))
      val plan =
        base.plan.copy(
          blocks =
            base.plan.blocks.mapIndexed { index, block ->
              if (index == STRENGTH) {
                block.copy(items = block.items.map { it.copy(restSec = null) })
              } else {
                block
              }
            },
        )
      val workouts = FakeRunWorkouts(base.copy(plan = plan))
      val vm = viewModel(workouts, timer)
      val run = ready(vm)
      assertEquals(0, run.restSec)

      vm.onAdjustEvent(RunAdjustEvent.Rest)
      advanceUntilIdle()

      assertEquals(emptyList<String>(), timer.calls)
      assertEquals(emptyList<SetLog>(), workouts.setWrites)
    }

  @Test
  fun `skipping a running rest calls the controller once`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val workouts = FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP)))
      val vm = viewModel(workouts, timer)
      ready(vm)
      timer.emit(
        RunVmFixtures.status(
          STRENGTH,
          TimerPhase.Rest,
          remaining = REST_SEC.seconds,
          restOnly = true,
        ),
      )

      vm.skipRest()
      advanceUntilIdle()

      assertEquals(listOf("skipPhase"), timer.calls)
      assertEquals(emptyList<SetLog>(), workouts.setWrites)
      assertEquals(emptyList<MetconResult>(), workouts.timerDrafts)
    }

  @Test
  fun `a finished rest cannot be skipped again`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm =
        viewModel(FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP))), timer)
      ready(vm)
      timer.emit(RunVmFixtures.status(STRENGTH, TimerPhase.Finished, restOnly = true))

      vm.skipRest()
      advanceUntilIdle()

      assertEquals(emptyList<String>(), timer.calls)
    }

  @Test
  fun `a rest phase inside a block timer is not the between sets rest`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm =
        viewModel(FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP))), timer)
      ready(vm)
      timer.emit(RunVmFixtures.status(STRENGTH, TimerPhase.Rest, restOnly = false))

      vm.skipRest()
      advanceUntilIdle()

      assertEquals(emptyList<String>(), timer.calls)
    }

  @Test
  fun `a rest of another workout is not skipped`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm =
        viewModel(FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP))), timer)
      ready(vm)
      timer.emit(
        RunVmFixtures.status(STRENGTH, TimerPhase.Rest, restOnly = true).copy(workoutId = "other"),
      )

      vm.skipRest()
      advanceUntilIdle()

      assertEquals(emptyList<String>(), timer.calls)
    }

  private fun TestScope.ready(vm: WorkoutRunViewModel): RunUiState {
    val collector = launch { vm.state.collect {} }
    advanceUntilIdle()
    collector.cancel()
    return assertIs<RunScreenState.Ready>(vm.state.value).run
  }

  private fun viewModel(workouts: FakeRunWorkouts, timer: FakeTimer) =
    WorkoutRunViewModel(
      RunVmFixtures.ID,
      EditableRunWorkouts(workouts),
      PreviewVmFixtures.catalog,
      timer,
      SavedStateHandle(),
      text = { "Workout unavailable" },
      reworker = RecordingReworker(),
      clock = FixedClock(),
      appScope = noOpAppScope,
    )
}
