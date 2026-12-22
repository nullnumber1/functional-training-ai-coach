package com.nullnumber1.aifit.features.workout.run.vm

import androidx.lifecycle.SavedStateHandle
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.ui.R as CoreUiR
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.run.ui.RunScreenState
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** A start refused because of another workout must not touch the timer of that workout (#699). */
@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutRunRefusedStartTest {
  private val dispatcher = StandardTestDispatcher()
  private val generated = RunVmFixtures.record(status = WorkoutStatus.Generated)

  @BeforeTest
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @AfterTest
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `a refused start shows the reason and sends no timer command`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm = viewModel(refusing(next = RunVmFixtures.record().copy(id = "other")), timer)

      val state = settledState(vm)
      vm.startPause()
      vm.roundTap()
      advanceUntilIdle()

      assertEquals(
        CoreUiR.string.workout_in_progress_first.toString(),
        assertIs<RunScreenState.Error>(state).message,
      )
      assertEquals(emptyList(), timer.calls)
    }

  @Test
  fun `a start that failed for another reason still opens the workout`() =
    runTest(dispatcher) {
      val vm = viewModel(refusing(next = generated), FakeTimer())

      assertIs<RunScreenState.Ready>(settledState(vm))
    }

  private fun refusing(next: WorkoutRecord): WorkoutRepository {
    val base = FakeRunWorkouts(generated)
    return object : WorkoutRepository by base {
      override suspend fun start(id: String): Unit = error("synthetic refusal")

      override fun observeNext(): Flow<WorkoutRecord?> = flowOf(next)
    }
  }

  private fun TestScope.settledState(vm: WorkoutRunViewModel): RunScreenState {
    val collector = launch { vm.state.collect {} }
    advanceUntilIdle()
    collector.cancel()
    return vm.state.value
  }

  private fun viewModel(workouts: WorkoutRepository, timer: FakeTimer) =
    WorkoutRunViewModel(
      RunVmFixtures.ID,
      workouts,
      PreviewVmFixtures.catalog,
      timer,
      SavedStateHandle(),
      text = { it.toString() },
      clock = FixedClock(),
      appScope = noOpAppScope,
    )
}
