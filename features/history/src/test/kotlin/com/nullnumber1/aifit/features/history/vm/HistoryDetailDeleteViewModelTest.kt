package com.nullnumber1.aifit.features.history.vm

import app.cash.turbine.test
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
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
class HistoryDetailDeleteViewModelTest {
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
  fun `request opens the dialog and cancel leaves the record untouched`() =
    runTest(dispatcher) {
      val workouts = FakeWorkouts(listOf(completedWorkout))
      val viewModel = detailViewModel(workouts)

      viewModel.state.test {
        assertEquals(HistoryDetailVmState.Loading, awaitItem())
        advanceUntilIdle()
        assertFalse((expectMostRecentItem() as HistoryDetailVmState.Content).deleteConfirmation)

        viewModel.requestDelete()
        advanceUntilIdle()
        assertTrue((expectMostRecentItem() as HistoryDetailVmState.Content).deleteConfirmation)
        assertEquals(emptyList<String>(), workouts.deletions)
        assertEquals(completedWorkout, workouts.get(completedWorkout.id))

        viewModel.dismissDelete()
        advanceUntilIdle()
        assertFalse((expectMostRecentItem() as HistoryDetailVmState.Content).deleteConfirmation)
        assertEquals(emptyList<String>(), workouts.deletions)
        assertEquals(completedWorkout, workouts.get(completedWorkout.id))
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `confirm deletes once and asks the route to go back`() =
    runTest(dispatcher) {
      val workouts = FakeWorkouts(listOf(completedWorkout))
      val viewModel = detailViewModel(workouts)

      viewModel.state.test {
        assertEquals(HistoryDetailVmState.Loading, awaitItem())
        advanceUntilIdle()
        viewModel.requestDelete()
        advanceUntilIdle()
        assertTrue((expectMostRecentItem() as HistoryDetailVmState.Content).deleteConfirmation)

        viewModel.backEvents.test {
          viewModel.confirmDelete()
          advanceUntilIdle()
          assertEquals(Unit, awaitItem())
          cancelAndIgnoreRemainingEvents()
        }
        assertEquals(listOf(completedWorkout.id), workouts.deletions)
        assertNull(workouts.get(completedWorkout.id))
        assertEquals(HistoryDetailVmState.NotFound, expectMostRecentItem())
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `generated and in progress workouts cannot open the dialog`() =
    runTest(dispatcher) {
      val generated = generatedWorkout("g", Instant.fromEpochMilliseconds(1_796_000_000_000L))
      listOf(generated, generated.copy(status = WorkoutStatus.InProgress)).forEach { workout ->
        val workouts = FakeWorkouts(listOf(workout))
        val viewModel = detailViewModel(workouts, workout.id)
        viewModel.state.test {
          assertEquals(HistoryDetailVmState.Loading, awaitItem())
          advanceUntilIdle()
          assertTrue(expectMostRecentItem() is HistoryDetailVmState.Content)

          // No dialog event must be emitted for a session that is not history.
          viewModel.requestDelete()
          advanceUntilIdle()
          assertFalse((viewModel.state.value as HistoryDetailVmState.Content).deleteConfirmation)
          assertEquals(emptyList<String>(), workouts.deletions)
          cancelAndIgnoreRemainingEvents()
        }
      }
    }

  @Test
  fun `a failed delete keeps the confirmation open and can be retried`() =
    runTest(dispatcher) {
      val workouts = FakeWorkouts(listOf(completedWorkout))
      workouts.deleteFailure = IllegalStateException("synthetic delete failure")
      val viewModel = detailViewModel(workouts)

      viewModel.state.test {
        assertEquals(HistoryDetailVmState.Loading, awaitItem())
        advanceUntilIdle()
        viewModel.requestDelete()
        advanceUntilIdle()
        assertTrue((expectMostRecentItem() as HistoryDetailVmState.Content).deleteConfirmation)

        viewModel.confirmDelete()
        advanceUntilIdle()
        val failed = expectMostRecentItem() as HistoryDetailVmState.Content
        assertTrue(failed.deleteConfirmation)
        assertTrue(failed.deleteError)
        assertEquals(listOf(completedWorkout.id), workouts.deletions)
        assertEquals(completedWorkout, workouts.get(completedWorkout.id))
        viewModel.backEvents.test {
          expectNoEvents()
          cancelAndIgnoreRemainingEvents()
        }

        // The same dismiss callback serves Cancel and tapping outside the dialog.
        viewModel.dismissDelete()
        advanceUntilIdle()
        val dismissed = expectMostRecentItem() as HistoryDetailVmState.Content
        assertFalse(dismissed.deleteConfirmation)
        assertFalse(dismissed.deleteError)
        assertEquals(completedWorkout, workouts.get(completedWorkout.id))
        assertEquals(listOf(completedWorkout.id), workouts.deletions)

        workouts.deleteFailure = null
        viewModel.requestDelete()
        advanceUntilIdle()
        assertTrue((expectMostRecentItem() as HistoryDetailVmState.Content).deleteConfirmation)
        viewModel.backEvents.test {
          viewModel.confirmDelete()
          advanceUntilIdle()
          assertEquals(Unit, awaitItem())
          cancelAndIgnoreRemainingEvents()
        }
        assertEquals(listOf(completedWorkout.id, completedWorkout.id), workouts.deletions)
        assertNull(workouts.get(completedWorkout.id))
        cancelAndIgnoreRemainingEvents()
      }
    }

  private fun detailViewModel(
    workouts: FakeWorkouts,
    id: String = completedWorkout.id,
  ) = HistoryDetailViewModel(id, workouts, FakeCatalog(), historyZone)
}
