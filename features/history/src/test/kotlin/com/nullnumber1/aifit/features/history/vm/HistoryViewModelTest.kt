package com.nullnumber1.aifit.features.history.vm

import app.cash.turbine.test
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.features.history.detail.HistoryDetailUiState
import com.nullnumber1.aifit.features.history.detail.SetFact
import com.nullnumber1.aifit.features.history.list.HistoryListUiState
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant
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
class HistoryViewModelTest {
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
  fun `generated-only history reaches Empty`() =
    runTest(dispatcher) {
      val generated = generatedWorkout("g", Instant.parse("2026-10-01T03:00:00Z"))
      val viewModel = HistoryListViewModel(FakeWorkouts(listOf(generated)), historyZone)

      viewModel.state.test {
        assertEquals(HistoryListUiState.Loading, awaitItem())
        advanceUntilIdle()
        assertEquals(HistoryListUiState.Empty, expectMostRecentItem())
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `list hides generated workouts and emits the remaining rows`() =
    runTest(dispatcher) {
      val generated = generatedWorkout("g", Instant.parse("2026-10-03T03:00:00Z"))
      val workouts = FakeWorkouts(listOf(completedWorkout, generated))
      val viewModel = HistoryListViewModel(workouts, historyZone)

      viewModel.state.test {
        assertEquals(HistoryListUiState.Loading, awaitItem())
        advanceUntilIdle()
        val state = expectMostRecentItem() as HistoryListUiState.Content
        assertEquals(listOf("w1"), state.rows.map { it.id })
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `list follows repository updates while collected`() =
    runTest(dispatcher) {
      val workouts = FakeWorkouts(listOf(completedWorkout))
      val viewModel = HistoryListViewModel(workouts, historyZone)

      viewModel.state.test {
        assertEquals(HistoryListUiState.Loading, awaitItem())
        advanceUntilIdle()
        assertTrue(expectMostRecentItem() is HistoryListUiState.Content)

        workouts.publish(emptyList())
        advanceUntilIdle()
        assertEquals(HistoryListUiState.Empty, expectMostRecentItem())
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `deleting the last workout leaves the list in its empty state`() =
    runTest(dispatcher) {
      val workouts = FakeWorkouts(listOf(completedWorkout))
      val viewModel = HistoryListViewModel(workouts, historyZone)

      viewModel.state.test {
        assertEquals(HistoryListUiState.Loading, awaitItem())
        advanceUntilIdle()
        assertTrue(expectMostRecentItem() is HistoryListUiState.Content)

        workouts.delete(completedWorkout.id)
        advanceUntilIdle()
        assertEquals(HistoryListUiState.Empty, expectMostRecentItem())
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `a failed history read reaches Error instead of endless loading`() =
    runTest(dispatcher) {
      val viewModel =
        HistoryListViewModel(
          FakeWorkouts(failure = IllegalStateException("synthetic read failure")),
          historyZone,
        )

      viewModel.state.test {
        assertEquals(HistoryListUiState.Loading, awaitItem())
        advanceUntilIdle()
        assertEquals(HistoryListUiState.Error, expectMostRecentItem())
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `cancellation is not turned into a history Error`() =
    runTest(dispatcher) {
      val viewModel =
        HistoryListViewModel(
          FakeWorkouts(failure = CancellationException("synthetic cancellation")),
          historyZone,
        )

      viewModel.state.test {
        assertEquals(HistoryListUiState.Loading, awaitItem())
        advanceUntilIdle()
        expectNoEvents()
        cancelAndIgnoreRemainingEvents()
      }
      assertEquals(HistoryListUiState.Loading, viewModel.state.value)
    }

  @Test
  fun `missing workout reaches NotFound`() =
    runTest(dispatcher) {
      val viewModel = detailViewModel(FakeWorkouts(emptyList()))

      viewModel.state.test {
        assertEquals(HistoryDetailVmState.Loading, awaitItem())
        advanceUntilIdle()
        assertEquals(HistoryDetailVmState.NotFound, expectMostRecentItem())
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `detail combines the record with catalog names and resolved captions`() =
    runTest(dispatcher) {
      val viewModel = detailViewModel(FakeWorkouts(listOf(completedWorkout)))

      viewModel.state.test {
        assertEquals(HistoryDetailVmState.Loading, awaitItem())
        advanceUntilIdle()
        val content = expectMostRecentItem() as HistoryDetailVmState.Content
        assertEquals("Morning strength", content.title)
        assertEquals("Back squat", content.blocks[0].items[0].name)
        val ready =
          content.toUiState(errorText = "Synthetic resource error text")
            as HistoryDetailUiState.Content
        assertEquals(
          listOf(SetFact(60.0, 5, null), SetFact(62.5, 5, null)),
          ready.blocks[0].items[0].sets,
        )
        assertEquals(MetconResult(1, 5, 12, null, false), ready.blocks[1].metconResult)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `a failed card read reaches Error without leaking the exception message`() =
    runTest(dispatcher) {
      val viewModel =
        HistoryDetailViewModel(
          completedWorkout.id,
          FakeWorkouts(failure = IllegalStateException("synthetic read failure")),
          FakeCatalog(),
          historyZone,
        )

      viewModel.state.test {
        assertEquals(HistoryDetailVmState.Loading, awaitItem())
        advanceUntilIdle()
        assertEquals(HistoryDetailVmState.Error, expectMostRecentItem())
        cancelAndIgnoreRemainingEvents()
      }

      val errorText = "Synthetic resource error text"
      val uiState = HistoryDetailVmState.Error.toUiState(errorText = errorText)
      assertEquals(HistoryDetailUiState.Error(errorText), uiState)
      assertFalse(
        (uiState as HistoryDetailUiState.Error).message.contains("synthetic read failure"),
      )
    }

  private fun detailViewModel(workouts: FakeWorkouts) =
    HistoryDetailViewModel(completedWorkout.id, workouts, FakeCatalog(), historyZone)
}
