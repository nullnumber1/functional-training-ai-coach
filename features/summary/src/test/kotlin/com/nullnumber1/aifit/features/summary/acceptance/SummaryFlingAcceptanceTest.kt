package com.nullnumber1.aifit.features.summary.acceptance

import android.content.Context
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.ui.testing.NoMagnifier
import com.nullnumber1.aifit.features.summary.BlockSummary
import com.nullnumber1.aifit.features.summary.DebriefUiState
import com.nullnumber1.aifit.features.summary.R
import com.nullnumber1.aifit.features.summary.SummaryScreen
import com.nullnumber1.aifit.features.summary.SummaryTags
import com.nullnumber1.aifit.features.summary.SummaryUiState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val ONE_LINE = "Deadlift 10"
private const val TWO_LINES = "Deadlift 10\nDeadlift 11"
private val flingKeyboard = 300.dp

/** Acceptance tests of #727 on Summary. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SummaryFlingAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val stage by lazy {
    CursorLineStage(
      compose,
      SummaryTags.SCROLL,
      ApplicationProvider.getApplicationContext<Context>().getString(R.string.summary_how_it_went),
      hasSetTextAction(),
    ) { note, onNote ->
      SummaryScreen(
        state =
          SummaryUiState(
            workoutTitle = "Full body",
            // Enough blocks for a form that is longer than the window.
            blocks = List(6) { BlockSummary("Block $it", BlockRating.Ok, BlockKind.Strength) },
            effort = 8,
            howItWent = note,
          ),
        onEffort = {},
        onBlockRating = { _, _ -> },
        onHowItWent = onNote,
        onDictate = {},
        onSave = {},
        // The error of the coach leaves room under the note for the fling.
        debrief = DebriefUiState.Failed(AiFailureKind.Server),
      )
    }
  }

  @Test
  fun `the keyboard over a one-line note does not stop the fling`() {
    openNote(ONE_LINE)
    stage.tapAndFling(0)
    stage.coverDuringFling(flingKeyboard)
  }

  @Test
  fun `the keyboard over a two-line note does not stop the fling`() {
    openNote(TWO_LINES)
    stage.tapAndFling(1)
    stage.coverDuringFling(flingKeyboard)
  }

  @Test
  fun `a keyboard that rises in frames does not stop the fling`() {
    openNote(ONE_LINE)
    stage.tapAndFling(0)
    stage.coverDuringFling(flingKeyboard, rising = true)
  }

  @Test
  @Config(shadows = [NoMagnifier::class])
  fun `the keyboard over a word selected by a double tap does not stop the fling`() {
    openNote(ONE_LINE)
    stage.tapAndFling(0, doubleTap = true)
    assertFalse(stage.selection.collapsed, "setup: no word is selected")
    stage.coverDuringFling(flingKeyboard)
  }

  @Test
  fun `the keyboard over an empty note does not stop the fling`() {
    openNote("")
    stage.tapAndFling(0)
    stage.coverDuringFling(flingKeyboard)
  }

  @Test
  fun `the keyboard under the finger does not turn the screen back`() {
    openNote(ONE_LINE)
    stage.tapAndFlingUnderKeyboard(0, flingKeyboard)
    stage.assertFlingDoesNotReturn()
  }

  @Test
  fun `a tap without a scroll brings the line above the keyboard`() {
    openNote(ONE_LINE)
    stage.tapLine(0)
    stage.showKeyboard(flingKeyboard)
    stage.assertCursorLineClear("after the keyboard")
  }

  @Test
  fun `typing after the fling brings the line into view`() {
    flingUnderKeyboard()
    stage.type("0")
    stage.assertCursorLineClear("after typing")
  }

  @Test
  fun `a move of the cursor after the fling brings its line into view`() {
    flingUnderKeyboard()
    stage.pressLeft()
    stage.assertCursorLineClear("after the move")
  }

  @Test
  fun `a tap after the fling and Back brings the line above the keyboard`() {
    flingUnderKeyboard()
    stage.hideKeyboard()
    stage.centerLine(0)
    stage.tapLine(0)
    stage.showKeyboard(flingKeyboard)
    stage.assertCursorLineClear("after the second tap")
  }

  @Test
  fun `text that changes during the fling is kept and its line comes back with the cursor`() {
    openNote(ONE_LINE)
    stage.tapAndFling(0)
    stage.keyboardDuringFling(flingKeyboard)
    stage.replaceTextDuringFling(TWO_LINES)
    compose.mainClock.autoAdvance = true
    stage.settle()
    assertEquals(TWO_LINES, stage.text)
    stage.pressLeft()
    stage.assertCursorLineClear("after the move")
  }

  private fun openNote(note: String) {
    stage.open(note)
    stage.focusAndCloseKeyboard(stage.lastLine, flingKeyboard)
  }

  /** Whether the screen turned back is judged by the tests above. */
  private fun flingUnderKeyboard() {
    openNote(ONE_LINE)
    stage.tapAndFling(0)
    stage.keyboardDuringFling(flingKeyboard)
    compose.mainClock.autoAdvance = true
    stage.settle()
  }
}
