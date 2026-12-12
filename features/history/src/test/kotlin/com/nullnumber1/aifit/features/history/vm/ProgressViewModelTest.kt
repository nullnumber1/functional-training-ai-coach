package com.nullnumber1.aifit.features.history.vm

import app.cash.turbine.test
import com.nullnumber1.aifit.core.ui.label.AppDateFormatter
import java.io.IOException
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProgressViewModelTest {
  private val dispatcher = StandardTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `no completed workouts reaches Empty`() =
    runTest(dispatcher) {
      val viewModel =
        ProgressViewModel(FakeWorkouts(emptyList()), FakeCatalog(), progressClock, progressZone)
      viewModel.setDateFormatter(AppDateFormatter(Locale.ENGLISH))

      viewModel.state.test {
        assertEquals(ProgressVmState.Loading, awaitItem())
        advanceUntilIdle()
        assertEquals(ProgressVmState.Empty, expectMostRecentItem())
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `selection starts at the first lift and follows selectExercise`() =
    runTest(dispatcher) {
      val workouts =
        FakeWorkouts(
          listOf(
            weightedWorkout("w1", "2026-11-02T12:00:00Z", "squat", 80.0),
            weightedWorkout("w2", "2026-12-07T12:00:00Z", "squat", 82.5),
            weightedWorkout("w3", "2026-11-02T12:00:00Z", "bench", 60.0),
            weightedWorkout("w4", "2026-12-07T12:00:00Z", "bench", 62.5),
          ),
        )
      val viewModel = ProgressViewModel(workouts, FakeCatalog(), progressClock, progressZone)
      viewModel.setDateFormatter(AppDateFormatter(Locale.ENGLISH))

      viewModel.state.test {
        assertEquals(ProgressVmState.Loading, awaitItem())
        advanceUntilIdle()
        val initial = expectMostRecentItem() as ProgressVmState.Content
        assertEquals(listOf("bench", "squat"), initial.exercises.map { it.exerciseId })
        assertEquals("bench", initial.selectedExerciseId)

        viewModel.selectExercise("squat")
        advanceUntilIdle()
        val selected = expectMostRecentItem() as ProgressVmState.Content
        assertEquals("squat", selected.selectedExerciseId)
        assertEquals(
          2,
          selected.exercises.single { it.exerciseId == "squat" }.topKg.size,
        )
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `failed read reaches Error and retryLoad rebuilds the charts`() =
    runTest(dispatcher) {
      val workouts =
        FakeWorkouts(
          listOf(
            weightedWorkout("w1", "2026-11-02T12:00:00Z", "squat", 80.0),
            weightedWorkout("w2", "2026-12-07T12:00:00Z", "squat", 82.5),
          ),
          failure = IOException("synthetic read failure"),
        )
      val viewModel = ProgressViewModel(workouts, FakeCatalog(), progressClock, progressZone)
      viewModel.setDateFormatter(AppDateFormatter(Locale.ENGLISH))

      viewModel.state.test {
        assertEquals(ProgressVmState.Loading, awaitItem())
        advanceUntilIdle()
        assertEquals(ProgressVmState.Error, expectMostRecentItem())

        workouts.failure = null
        viewModel.retryLoad()
        advanceUntilIdle()
        assertTrue(expectMostRecentItem() is ProgressVmState.Content)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `cancellation is not converted into a progress Error`() =
    runTest(dispatcher) {
      val workouts = FakeWorkouts(emptyList(), CancellationException("synthetic cancellation"))
      val viewModel = ProgressViewModel(workouts, FakeCatalog(), progressClock, progressZone)
      viewModel.setDateFormatter(AppDateFormatter(Locale.ENGLISH))

      viewModel.state.test {
        assertEquals(ProgressVmState.Loading, awaitItem())
        advanceUntilIdle()
        expectNoEvents()
        assertEquals(ProgressVmState.Loading, viewModel.state.value)
        cancelAndIgnoreRemainingEvents()
      }
    }
}
