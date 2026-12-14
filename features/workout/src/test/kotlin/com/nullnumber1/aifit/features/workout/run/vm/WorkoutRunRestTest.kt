package com.nullnumber1.aifit.features.workout.run.vm

import androidx.lifecycle.SavedStateHandle
import com.nullnumber1.aifit.core.model.history.SetLog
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
