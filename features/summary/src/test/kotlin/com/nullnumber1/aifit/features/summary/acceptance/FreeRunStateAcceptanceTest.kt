package com.nullnumber1.aifit.features.summary.acceptance

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.features.summary.DebriefUiState
import com.nullnumber1.aifit.features.summary.ReviewField
import com.nullnumber1.aifit.features.summary.SummaryReducer.Event
import com.nullnumber1.aifit.features.summary.reviewFields
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Acceptance tests of #622: criterion 3 and the break scenarios that need no screen. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class FreeRunStateAcceptanceTest {
  private val dispatcher = StandardTestDispatcher()
  private val appScope = CoroutineScope(dispatcher)

  @Before fun setUp() = Dispatchers.setMain(dispatcher)

  @After
  fun tearDown() {
    appScope.cancel()
    Dispatchers.resetMain()
  }

  @Test
  fun `the review shows and stores one fact for a set fact and a run fact`() =
    runTest(dispatcher) {
      val debrief = FreeRunDebrief(appScope, SET_AND_RUN_FACT)
      advanceUntilIdle()
      debrief.describeRun()
      advanceUntilIdle()

      assertEquals(5_000.0, debrief.runRow.actual?.distanceM)
      assertEquals(1_500, debrief.runRow.actual?.timeSec)

      debrief.viewModel.onEvent(Event.Save)
      advanceUntilIdle()

      val log = debrief.stored.single().setLogs.single()
      assertEquals(5_000.0, log.distanceM)
      assertEquals(1_500, log.timeSec)
    }

  @Test
  fun `two Save events store the run once`() =
    runTest(dispatcher) {
      val debrief = FreeRunDebrief(appScope, SET_AND_RUN_FACT)
      advanceUntilIdle()
      debrief.describeRun()
      advanceUntilIdle()

      debrief.viewModel.onEvent(Event.Save)
      debrief.viewModel.onEvent(Event.Save)
      advanceUntilIdle()

      assertEquals(1, debrief.stored.single().setLogs.size)
      assertEquals(1, debrief.completions)
    }

  @Test
  fun `process death in the review keeps the feedback and extracts the run again`() =
    runTest(dispatcher) {
      val savedState = SavedStateHandle()
      val killed = FreeRunDebrief(appScope, SET_AND_RUN_FACT, savedState = savedState)
      advanceUntilIdle()
      killed.viewModel.onEvent(Event.BlockRatingChanged(0, BlockRating.entries.first()))
      killed.describeRun()
      advanceUntilIdle()
      assertTrue(killed.ready.summary.debrief is DebriefUiState.Review)
      assertTrue(killed.stored.isEmpty())

      val restored = FreeRunDebrief(appScope, SET_AND_RUN_FACT, savedState = savedState)
      advanceUntilIdle()
      assertEquals(7, restored.ready.summary.effort)
      assertEquals("Synthetic run note.", restored.ready.summary.howItWent)
      assertEquals(BlockRating.entries.first(), restored.ready.summary.blocks.first().rating)
      assertEquals(DebriefUiState.Idle, restored.ready.summary.debrief)

      restored.viewModel.onEvent(Event.Continue)
      advanceUntilIdle()

      assertEquals(5_000.0, restored.runRow.actual?.distanceM)
      assertEquals(1_500, restored.runRow.actual?.timeSec)
    }

  @Test
  fun `a run that is missing in the catalog keeps the run editor`() =
    runTest(dispatcher) {
      val debrief = FreeRunDebrief(appScope, NO_FACTS, catalog = EmptyCatalog)
      advanceUntilIdle()
      debrief.describeRun()
      advanceUntilIdle()

      assertEquals(
        listOf(ReviewField.Distance, ReviewField.Time),
        reviewFields(debrief.runRow, capped = false),
      )
    }
}
