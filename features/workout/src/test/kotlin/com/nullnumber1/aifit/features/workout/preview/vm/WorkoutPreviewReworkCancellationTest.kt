package com.nullnumber1.aifit.features.workout.preview.vm

import app.cash.turbine.test
import com.nullnumber1.aifit.core.ai.usecase.ReworkOutcome
import com.nullnumber1.aifit.core.ai.usecase.WorkoutReworker
import com.nullnumber1.aifit.features.workout.preview.PreviewUiState
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutPreviewReworkCancellationTest {
  private val dispatcher = StandardTestDispatcher()
  private val appScope = CoroutineScope(StandardTestDispatcher())

  @BeforeTest
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @AfterTest
  fun tearDown() {
    Dispatchers.resetMain()
    appScope.cancel()
  }

  @Test
  fun `cancelled rework clears the busy indicator`() =
    runTest(dispatcher) {
      val gate = CompletableDeferred<Unit>()
      val reworker = WorkoutReworker { _, _ ->
        gate.await()
        ReworkOutcome.Reworked
      }
      val vm = PreviewVmFixtures.viewModel(appScope = appScope, reworker = reworker)
      vm.state.test {
        assertEquals(PreviewUiState.Loading, awaitItem())
        awaitItem()
        vm.onFeedbackChange("less pressing")
        awaitItem()
        vm.rework()
        runCurrent()
        assertTrue((awaitItem() as PreviewUiState.Content).reworking)

        gate.cancel(CancellationException("synthetic client closed"))
        advanceUntilIdle()
        val cleared = expectMostRecentItem() as PreviewUiState.Content
        assertFalse(cleared.reworking)
        assertEquals("less pressing", cleared.feedback)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `cancelling a rework keeps the text and enables Rework again`() =
    runTest(dispatcher) {
      val gates = List(2) { CompletableDeferred<Unit>() }
      var calls = 0
      val reworker = WorkoutReworker { _, _ ->
        val gate = gates[calls++]
        gate.await()
        ReworkOutcome.Reworked
      }
      val vm = PreviewVmFixtures.viewModel(appScope = appScope, reworker = reworker)
      vm.state.test {
        assertEquals(PreviewUiState.Loading, awaitItem())
        awaitItem()
        vm.onFeedbackChange("shorter warm-up")
        awaitItem()
        vm.rework()
        runCurrent()
        assertTrue((awaitItem() as PreviewUiState.Content).reworking)

        vm.onSheetEvent(PreviewSheetEvent.CancelRework)
        advanceUntilIdle()
        val cancelled = expectMostRecentItem() as PreviewUiState.Content
        assertFalse(cancelled.reworking)
        assertEquals("shorter warm-up", cancelled.feedback)

        // The same feedback can be sent again: the second attempt starts a fresh request.
        vm.rework()
        runCurrent()
        assertTrue((awaitItem() as PreviewUiState.Content).reworking)
        assertEquals(2, calls)
        gates[1].complete(Unit)
        advanceUntilIdle()
        cancelAndIgnoreRemainingEvents()
      }
    }
}
