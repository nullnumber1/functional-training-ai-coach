package com.nullnumber1.aifit.features.history.vm

import app.cash.turbine.test
import com.nullnumber1.aifit.core.data.workout.PendingDebriefProcessor
import kotlin.test.assertEquals
import kotlin.test.assertTrue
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

private class FakeProcessor(private val result: Boolean) : PendingDebriefProcessor {
  val ids = mutableListOf<String>()

  override suspend fun processOne(id: String): Boolean {
    ids += id
    return result
  }
}

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryDebriefViewModelTest {
  private val dispatcher = StandardTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun viewModel(
    record: com.nullnumber1.aifit.core.model.history.WorkoutRecord,
    processor: PendingDebriefProcessor,
  ) =
    HistoryDetailViewModel(
      record.id,
      FakeWorkouts(listOf(record)),
      FakeCatalog(),
      historyZone,
      processor = processor,
    )

  @Test
  fun `process now writes facts once and clears the busy state`() =
    runTest(dispatcher) {
      val record = completedWorkout.copy(debriefPending = true)
      val processor = FakeProcessor(result = true)
      val viewModel = viewModel(record, processor)

      viewModel.state.test {
        assertTrue(awaitItem() is HistoryDetailVmState.Loading)
        advanceUntilIdle()
        assertTrue(expectMostRecentItem() is HistoryDetailVmState.Content)

        viewModel.processNow()
        advanceUntilIdle()
        assertEquals(listOf(record.id), processor.ids)
        val done = expectMostRecentItem() as HistoryDetailVmState.Content
        assertTrue(done.debriefPending)
        assertTrue(!done.processing)
        assertTrue(!done.processError)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `a failed attempt stays pending and can be retried`() =
    runTest(dispatcher) {
      val record = completedWorkout.copy(debriefPending = true)
      val processor = FakeProcessor(result = false)
      val viewModel = viewModel(record, processor)

      viewModel.state.test {
        assertTrue(awaitItem() is HistoryDetailVmState.Loading)
        advanceUntilIdle()
        viewModel.processNow()
        advanceUntilIdle()
        val failed = expectMostRecentItem() as HistoryDetailVmState.Content
        assertTrue(failed.processError)
        assertTrue(!failed.processing)
        viewModel.processNow()
        advanceUntilIdle()
        assertEquals(listOf(record.id, record.id), processor.ids)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `process now is ignored when the debrief is not pending`() =
    runTest(dispatcher) {
      val processor = FakeProcessor(result = true)
      val viewModel = viewModel(completedWorkout, processor)

      viewModel.state.test {
        assertTrue(awaitItem() is HistoryDetailVmState.Loading)
        advanceUntilIdle()
        viewModel.processNow()
        advanceUntilIdle()
        assertTrue(processor.ids.isEmpty())
        cancelAndIgnoreRemainingEvents()
      }
    }
}
