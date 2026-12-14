package com.nullnumber1.aifit.features.summary

import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.features.summary.SummaryReducer.Event
import com.nullnumber1.aifit.features.summary.SummaryReducer.reduce
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class SummaryReducerTest {

  private val state =
    SummaryUiState(
      workoutTitle = "Morning strength",
      blocks = listOf(BlockSummary("Warm-up"), BlockSummary("Strength")),
    )

  @Test
  fun `default state has no effort and cannot be saved`() {
    val empty = SummaryUiState(workoutTitle = "Workout summary")

    assertNull(empty.effort)
    assertEquals(emptyList<BlockSummary>(), empty.blocks)
    assertEquals("", empty.howItWent)
    assertFalse(empty.canSave)
  }

  @Test
  fun `selecting effort enables save and leaves the previous state unchanged`() {
    val selected = reduce(state, Event.EffortChanged(7))

    assertEquals(7, selected.effort)
    assertTrue(selected.canSave)
    assertNull(state.effort)
    assertFalse(state.canSave)
  }

  @Test
  fun `effort can be changed and cleared`() {
    val selected = reduce(state, Event.EffortChanged(1))
    val changed = reduce(selected, Event.EffortChanged(SummaryUiState.MAX_EFFORT))
    val cleared = reduce(changed, Event.EffortChanged(0))

    assertEquals(1, selected.effort)
    assertEquals(SummaryUiState.MAX_EFFORT, changed.effort)
    assertNull(cleared.effort)
    assertFalse(cleared.canSave)
  }

  @Test
  fun `out of range effort is ignored`() {
    assertSame(state, reduce(state, Event.EffortChanged(-1)))
    assertSame(state, reduce(state, Event.EffortChanged(SummaryUiState.MAX_EFFORT + 1)))
  }

  @Test
  fun `block rating is set and cleared independently`() {
    val warmup = reduce(state, Event.BlockRatingChanged(0, BlockRating.Easy))
    val both = reduce(warmup, Event.BlockRatingChanged(1, BlockRating.Hard))
    val cleared = reduce(both, Event.BlockRatingChanged(0, null))

    assertEquals(BlockRating.Easy, warmup.blocks[0].rating)
    assertNull(warmup.blocks[1].rating)
    assertEquals(BlockRating.Easy, both.blocks[0].rating)
    assertEquals(BlockRating.Hard, both.blocks[1].rating)
    assertNull(cleared.blocks[0].rating)
    assertEquals(BlockRating.Hard, cleared.blocks[1].rating)
  }

  @Test
  fun `invalid block index is ignored`() {
    assertSame(state, reduce(state, Event.BlockRatingChanged(-1, BlockRating.Ok)))
    assertSame(state, reduce(state, Event.BlockRatingChanged(2, BlockRating.Ok)))
  }

  @Test
  fun `how it went can be typed and cleared`() {
    val typed = reduce(state, Event.HowItWentChanged("rack was busy"))

    assertEquals("rack was busy", typed.howItWent)
    assertEquals("", reduce(typed, Event.HowItWentChanged("")).howItWent)
  }

  @Test
  fun `how it went is cut at the shared free text limit`() {
    val typed = reduce(state, Event.HowItWentChanged("x".repeat(2_001)))

    assertEquals(2_000, typed.howItWent.length)
    assertEquals("x".repeat(2_000), typed.howItWent)
  }

  @Test
  fun `a row edit replaces its actual values and keeps other rows untouched`() {
    val skipped =
      ReviewRow(
        "s:0:0:0",
        ReviewTitle.Text("Squat"),
        ReviewValues(),
        ReviewValues(done = false),
      )
    val reviewState =
      state.copy(
        debrief =
          DebriefUiState.Review(
            listOf(skipped, skipped.copy(key = "s:0:0:1", actual = null)),
          ),
      )

    val edited =
      reduce(
        reviewState,
        Event.ReviewRowEdited("s:0:0:1", ReviewValues(kg = 62.5, reps = 6, done = true)),
      )

    val rows = (edited.debrief as DebriefUiState.Review).rows
    assertEquals(ReviewValues(done = false), rows[0].actual)
    assertEquals(62.5, rows[1].actual?.kg)
    assertEquals(true, rows[1].editableKg)
    assertEquals(false, rows[0].editableKg)
  }

  @Test
  fun `save does not change the state`() {
    val selected = reduce(state, Event.EffortChanged(5))

    assertSame(selected, reduce(selected, Event.Save))
  }

  @Test
  fun `a full feedback keeps all selections together`() {
    val withEffort = reduce(state, Event.EffortChanged(8))
    val withRating = reduce(withEffort, Event.BlockRatingChanged(1, BlockRating.Ok))
    val result = reduce(withRating, Event.HowItWentChanged("felt strong"))

    assertEquals(8, result.effort)
    assertTrue(result.canSave)
    assertEquals(BlockRating.Ok, result.blocks[1].rating)
    assertEquals("felt strong", result.howItWent)
    assertEquals("Morning strength", result.workoutTitle)
  }
}
