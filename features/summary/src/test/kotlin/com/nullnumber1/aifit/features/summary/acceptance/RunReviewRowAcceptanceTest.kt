package com.nullnumber1.aifit.features.summary.acceptance

import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.DebriefFacts
import com.nullnumber1.aifit.core.model.history.isRunSession
import com.nullnumber1.aifit.features.summary.ReviewField
import com.nullnumber1.aifit.features.summary.buildReviewRows
import com.nullnumber1.aifit.features.summary.reviewFields
import kotlin.test.Test
import kotlin.test.assertEquals

/** Acceptance tests of #622, criteria 1 and 5: which fields the editor of a review row offers. */
class RunReviewRowAcceptanceTest {
  private val runFields = listOf(ReviewField.Distance, ReviewField.Time)

  @Test
  fun `an outdoor run without a planned dose is edited by distance and time`() {
    assertEquals(runFields, fieldsOf(singleItemPlan("outdoor_run")))
  }

  @Test
  fun `a treadmill run without a planned dose is edited by distance and time`() {
    assertEquals(runFields, fieldsOf(singleItemPlan("treadmill_run")))
  }

  @Test
  fun `every run id that the extraction accepts is edited as a run`() {
    listOf("air_runner_run", "Running_Treadmill", "Trail_Running_Walking").forEach { id ->
      assertEquals(runFields, fieldsOf(singleItemPlan(id)), id)
    }
  }

  @Test
  fun `the shared run ids do not widen what counts as a run session`() {
    val sessions =
      listOf(
          "outdoor_run",
          "treadmill_run",
          "Running_Treadmill",
          "air_runner_run",
          "Trail_Running_Walking",
        )
        .filter { singleItemPlan(it).isRunSession() }

    assertEquals(listOf("outdoor_run", "treadmill_run", "Running_Treadmill"), sessions)
  }

  @Test
  fun `a run with a planned distance keeps the run editor`() {
    assertEquals(runFields, fieldsOf(singleItemPlan(distanceM = 3_000)))
  }

  @Test
  fun `a plank keeps the time field of the set editor`() {
    val plank = singleItemPlan("plank", format = BlockFormat.Sets, timeSec = 60)

    assertEquals(listOf(ReviewField.Time), fieldsOf(plank))
  }

  @Test
  fun `a weighted set keeps weight and reps`() {
    val squat = singleItemPlan("Barbell_Squat", format = BlockFormat.Sets, reps = 5, kg = 80.0)

    assertEquals(listOf(ReviewField.Kg, ReviewField.Reps), fieldsOf(squat))
  }

  @Test
  fun `an exercise with run inside its id is not a run`() {
    val crunches = singleItemPlan("Crunches", format = BlockFormat.Sets, timeSec = 60)

    assertEquals(listOf(ReviewField.Time), fieldsOf(crunches))
  }

  private fun fieldsOf(plan: WorkoutPlan): List<ReviewField> {
    val row = buildReviewRows(plan, DebriefFacts()).single { it.key == RUN_ROW }
    return reviewFields(row, capped = false)
  }
}
