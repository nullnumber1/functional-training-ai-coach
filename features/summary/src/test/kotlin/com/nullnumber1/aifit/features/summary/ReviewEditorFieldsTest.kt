package com.nullnumber1.aifit.features.summary

import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.history.parseRunClock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Field rules of the review editor: one case per block format and per set kind (F19). */
class ReviewEditorFieldsTest {

  private fun row(
    editor: ReviewEditorKind = ReviewEditorKind.Set,
    format: BlockFormat? = null,
    plan: ReviewValues = ReviewValues(),
    actual: ReviewValues? = null,
    loadPrescribed: Boolean = false,
  ) =
    ReviewRow(
      "k",
      ReviewTitle.Text("Exercise"),
      plan,
      actual,
      editor = editor,
      format = format,
      loadPrescribed = loadPrescribed,
    )

  @Test
  fun `amrap edits rounds and extra reps without a clock`() {
    val row =
      row(
        editor = ReviewEditorKind.Metcon,
        format = BlockFormat.Amrap,
        plan = ReviewValues(rounds = 5, timeSec = 300),
      )

    assertEquals(
      listOf(ReviewField.Rounds, ReviewField.ExtraReps),
      reviewFields(row, capped = false),
    )
  }

  @Test
  fun `for time edits the clock until the cap is hit`() {
    val row =
      row(
        editor = ReviewEditorKind.Metcon,
        format = BlockFormat.ForTime,
        plan = ReviewValues(timeSec = 600),
      )

    assertEquals(listOf(ReviewField.Time), reviewFields(row, capped = false))
    assertEquals(
      listOf(ReviewField.Rounds, ReviewField.ExtraReps),
      reviewFields(row, capped = true),
    )
    assertTrue(row.hasTimeCapToggle())
  }

  @Test
  fun `emom edits rounds only`() {
    val row = row(editor = ReviewEditorKind.Metcon, format = BlockFormat.Emom)

    assertEquals(listOf(ReviewField.Rounds), reviewFields(row, capped = false))
    assertFalse(row.hasTimeCapToggle())
  }

  @Test
  fun `intervals edit rounds only`() {
    val row = row(editor = ReviewEditorKind.Metcon, format = BlockFormat.Intervals)

    assertEquals(listOf(ReviewField.Rounds), reviewFields(row, capped = false))
  }

  @Test
  fun `tabata edits rounds only`() {
    val row = row(editor = ReviewEditorKind.Metcon, format = BlockFormat.Tabata)

    assertEquals(listOf(ReviewField.Rounds), reviewFields(row, capped = false))
  }

  @Test
  fun `a loaded set edits weight and reps`() {
    assertEquals(
      listOf(ReviewField.Kg, ReviewField.Reps),
      reviewFields(row(plan = ReviewValues(kg = 60.0, reps = 8)), capped = false),
    )
  }

  @Test
  fun `an RPE set keeps the weight field for a correction`() {
    assertEquals(
      listOf(ReviewField.Kg, ReviewField.Reps),
      reviewFields(
        row(plan = ReviewValues(reps = 8), loadPrescribed = true),
        capped = false,
      ),
    )
  }

  @Test
  fun `a bodyweight set edits reps only`() {
    assertEquals(
      listOf(ReviewField.Reps),
      reviewFields(row(plan = ReviewValues(reps = 12)), capped = false),
    )
  }

  @Test
  fun `a hold edits time only`() {
    assertEquals(
      listOf(ReviewField.Time),
      reviewFields(row(plan = ReviewValues(timeSec = 60)), capped = false),
    )
  }

  @Test
  fun `a run edits distance and time`() {
    assertEquals(
      listOf(ReviewField.Distance, ReviewField.Time),
      reviewFields(
        row(editor = ReviewEditorKind.Run, plan = ReviewValues(distanceM = 2_100.0, timeSec = 690)),
        capped = false,
      ),
    )
  }

  @Test
  fun `a set without a planned dose falls back to weight and reps`() {
    assertEquals(
      listOf(ReviewField.Kg, ReviewField.Reps),
      reviewFields(row(), capped = false),
    )
  }

  @Test
  fun `clock input reads minutes and seconds`() {
    assertEquals(65, parseRunClock("1:05"))
    assertEquals(30, parseRunClock("0:30"))
    assertEquals(754, parseRunClock("12:34"))
    assertEquals(3_725, parseRunClock("1:02:05"))
    assertEquals(65, parseRunClock(" 1:05 "))
  }

  @Test
  fun `clock input rejects invalid and empty text`() {
    assertNull(parseRunClock("1:60"))
    assertNull(parseRunClock("1:99"))
    assertNull(parseRunClock("abc"))
    assertNull(parseRunClock("1:2:3:4"))
    assertNull(parseRunClock("90"))
    assertNull(parseRunClock(""))
    assertNull(parseRunClock("  "))
    assertFalse(fieldValid(row(), ReviewField.Time, "1:60"))
    assertTrue(fieldValid(row(), ReviewField.Time, ""))
  }

  @Test
  fun `reps and rounds reject fractions and negatives`() {
    assertTrue(fieldValid(row(), ReviewField.Reps, "6"))
    assertTrue(fieldValid(row(), ReviewField.Reps, "0"))
    assertTrue(fieldValid(row(), ReviewField.Reps, ""))
    assertFalse(fieldValid(row(), ReviewField.Reps, "6.5"))
    assertFalse(fieldValid(row(), ReviewField.Reps, "-1"))
    assertFalse(fieldValid(row(), ReviewField.Reps, "abc"))
    assertFalse(fieldValid(row(), ReviewField.Rounds, "2.5"))
    assertFalse(fieldValid(row(), ReviewField.ExtraReps, "-3"))
  }

  @Test
  fun `weight accepts non-negative decimals`() {
    assertTrue(fieldValid(row(), ReviewField.Kg, "62.5"))
    assertTrue(fieldValid(row(), ReviewField.Kg, "62,5"))
    assertTrue(fieldValid(row(), ReviewField.Kg, "0"))
    assertFalse(fieldValid(row(), ReviewField.Kg, "-5"))
    assertFalse(fieldValid(row(), ReviewField.Kg, "heavy"))
  }

  @Test
  fun `a run needs a positive distance and clock`() {
    val run = row(editor = ReviewEditorKind.Run)

    assertTrue(fieldValid(run, ReviewField.Distance, "2.1"))
    assertTrue(fieldValid(run, ReviewField.Time, "0:30"))
    assertFalse(fieldValid(run, ReviewField.Distance, "0"))
    assertFalse(fieldValid(run, ReviewField.Time, "0:00"))
    assertTrue(fieldValid(row(plan = ReviewValues(timeSec = 60)), ReviewField.Time, "0:00"))
  }
}
