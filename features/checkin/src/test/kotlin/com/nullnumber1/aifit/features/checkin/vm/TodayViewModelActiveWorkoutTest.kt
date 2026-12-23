package com.nullnumber1.aifit.features.checkin.vm

import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.ai.usecase.GenerationOutcome
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.features.checkin.today.TodayUiState
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** Today requests no plan while a workout is in progress (F7, #699). */
@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModelActiveWorkoutTest {
  private val dispatcher = StandardTestDispatcher()
  private val active = workout("active", WorkoutStatus.InProgress)

  @BeforeTest
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @AfterTest
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `generation is not requested during a workout`() =
    runTest(dispatcher) {
      val generator = FakeGenerator()
      val viewModel = viewModel(FakeWorkouts(initialNext = active), generator)
      observe(viewModel)

      viewModel.generateWithoutCheckin()
      advanceUntilIdle()

      assertTrue(generator.calls.isEmpty())
      assertFalse(ready(viewModel).generating)
    }

  @Test
  fun `a retry after a failure is not sent once a workout is in progress`() =
    runTest(dispatcher) {
      val workouts = FakeWorkouts()
      val generator = FakeGenerator(GenerationOutcome.Failed(AiFailureKind.Offline, emptyList()))
      val viewModel = viewModel(workouts, generator)
      observe(viewModel)
      viewModel.generateWithoutCheckin()
      advanceUntilIdle()
      assertEquals(1, generator.calls.size)

      workouts.nextFlow.value = active
      viewModel.retry()
      advanceUntilIdle()

      assertEquals(1, generator.calls.size)
    }

  @Test
  fun `two presses in one frame send one request`() =
    runTest(dispatcher) {
      val generator =
        FakeGenerator(GenerationOutcome.Generated("new")).apply { gate = CompletableDeferred() }
      val viewModel = viewModel(FakeWorkouts(), generator)
      observe(viewModel)

      viewModel.generateWithoutCheckin()
      viewModel.generateWithoutCheckin()
      runCurrent()

      assertEquals(1, generator.calls.size)
      generator.gate?.complete(Unit)
      advanceUntilIdle()
    }

  @Test
  fun `a run becomes available when the active workout is gone`() =
    runTest(dispatcher) {
      val workouts = FakeWorkouts(initialNext = active)
      val viewModel = viewModel(workouts, FakeGenerator())
      observe(viewModel)
      assertFalse(ready(viewModel).runAvailable)

      workouts.nextFlow.value = null
      advanceUntilIdle()

      assertTrue(ready(viewModel).runAvailable)
    }

  private fun TestScope.observe(viewModel: TodayViewModel) {
    backgroundScope.launch(dispatcher) { viewModel.state.collect {} }
    advanceUntilIdle()
    runCurrent()
  }

  private fun ready(viewModel: TodayViewModel) = viewModel.state.value as TodayUiState.Ready

  private fun viewModel(workouts: FakeWorkouts, generator: FakeGenerator) =
    TodayViewModel(
      workouts = workouts,
      settings = FakeSettings(),
      generator = generator,
      clock = FixedClock(Instant.parse("2026-12-06T12:00:00Z")),
      zone = ZoneId.of("UTC"),
    )
}
