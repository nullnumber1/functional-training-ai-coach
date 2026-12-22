package com.nullnumber1.aifit.features.summary.acceptance

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.history.DebriefFacts
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.features.summary.ReviewRow
import com.nullnumber1.aifit.features.summary.SummaryReducer.Event
import com.nullnumber1.aifit.features.summary.buildReviewRows
import kotlin.test.assertEquals
import kotlin.test.assertNull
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

/** Acceptance tests of #658: a run has one review row with the total plan and the total result. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class RunTotalRowAcceptanceTest {
  private val dispatcher = StandardTestDispatcher()
  private val appScope = CoroutineScope(dispatcher)
  private val total =
    DebriefFacts(setLogs = listOf(SetLog(0, 0, 0, null, null, 480, true, 1_600.0)))

  @Before fun setUp() = Dispatchers.setMain(dispatcher)

  @After
  fun tearDown() {
    appScope.cancel()
    Dispatchers.resetMain()
  }

  @Test
  fun `repeats of a run share one row with the total plan and result`() {
    val row = onlyRow(buildReviewRows(plannedDose(sets = 4, distanceM = 400), total))

    assertEquals(1_600.0, row.plan.distanceM)
    assertEquals(1_600.0, row.actual?.distanceM)
    assertEquals(480, row.actual?.timeSec)
  }

  @Test
  fun `the planned time of repeats is the total as well`() {
    val row = onlyRow(buildReviewRows(plannedDose(sets = 3, timeSec = 300), DebriefFacts()))

    assertEquals(900, row.plan.timeSec)
    assertNull(row.actual)
  }

  @Test
  fun `a run without sets has one row planned by the rounds of the timer`() {
    val plan =
      plannedDose(sets = null, rounds = 6, format = BlockFormat.Intervals, distanceM = 400)

    val row = onlyRow(buildReviewRows(plan, DebriefFacts()))

    assertEquals(2_400.0, row.plan.distanceM)
  }

  @Test
  fun `the plan edited to three repeats changes the planned total`() {
    val row = onlyRow(buildReviewRows(plannedDose(sets = 3, distanceM = 400), DebriefFacts()))

    assertEquals(1_200.0, row.plan.distanceM)
  }

  @Test
  fun `strength and hold items keep one row for each set with the plan of one set`() {
    val squat =
      buildReviewRows(
          plannedDose("Barbell_Squat", 3, format = BlockFormat.Sets, reps = 5, kg = 80.0),
          DebriefFacts(),
        )
        .of("Barbell_Squat")
    val plank =
      buildReviewRows(
          plannedDose("plank", 2, format = BlockFormat.Sets, timeSec = 60),
          DebriefFacts(),
        )
        .of("plank")

    assertEquals(List(3) { 5 to 80.0 }, squat.map { it.plan.reps to it.plan.kg })
    assertEquals(listOf(60, 60), plank.map { it.plan.timeSec })
  }

  @Test
  fun `a run from Today shows and stores the values of its set fact`() =
    runTest(dispatcher) {
      val debrief = RunTotalDebrief(appScope, plannedDose(sets = 1), FREE_RUN_AS_SET)
      advanceUntilIdle()
      debrief.describe()
      advanceUntilIdle()

      assertEquals(5_000.0, debrief.runRow().actual?.distanceM)
      assertEquals(1_500, debrief.runRow().actual?.timeSec)

      debrief.viewModel.onEvent(Event.Save)
      advanceUntilIdle()

      assertEquals(5_000.0, debrief.storedRun().distanceM)
      assertEquals(1_500, debrief.storedRun().timeSec)
    }

  @Test
  fun `two Save events store the total of the run once`() =
    runTest(dispatcher) {
      val debrief =
        RunTotalDebrief(appScope, plannedDose(sets = 4, distanceM = 400), INTERVALS_TOTAL)
      advanceUntilIdle()
      debrief.describe()
      advanceUntilIdle()

      repeat(2) { debrief.viewModel.onEvent(Event.Save) }
      advanceUntilIdle()

      assertEquals(1_600.0, debrief.storedRun().distanceM)
      assertEquals(480, debrief.storedRun().timeSec)
      assertEquals(1, debrief.completions)
    }

  @Test
  fun `process death in the review stores nothing and the next extraction shows one total`() =
    runTest(dispatcher) {
      val plan = plannedDose(sets = 4, distanceM = 400)
      val savedState = SavedStateHandle()
      val killed = RunTotalDebrief(appScope, plan, INTERVALS_TOTAL, savedState)
      advanceUntilIdle()
      killed.describe()
      advanceUntilIdle()
      assertEquals(0, killed.saves)

      val restored = RunTotalDebrief(appScope, plan, INTERVALS_TOTAL, savedState)
      advanceUntilIdle()
      restored.viewModel.onEvent(Event.Continue)
      advanceUntilIdle()

      assertEquals(1_600.0, restored.runRow().actual?.distanceM)
      assertEquals(480, restored.runRow().actual?.timeSec)
    }

  private fun onlyRow(rows: List<ReviewRow>): ReviewRow {
    val run = rows.of(OUTDOOR_RUN)
    assertEquals(1, run.size, "one row expected for the run, got ${run.map { it.key }}")
    return run.first()
  }
}
