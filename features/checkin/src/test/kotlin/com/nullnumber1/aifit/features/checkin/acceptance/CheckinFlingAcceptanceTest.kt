package com.nullnumber1.aifit.features.checkin.acceptance

import android.content.Context
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.testing.NoMagnifier
import com.nullnumber1.aifit.features.checkin.CheckinScreen
import com.nullnumber1.aifit.features.checkin.CheckinTags
import com.nullnumber1.aifit.features.checkin.CheckinUiState
import com.nullnumber1.aifit.features.checkin.R
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val ONE_LINE = "Deadlift 10"
private const val TWO_LINES = "Deadlift 10\nDeadlift 11"
private val flingKeyboard = 300.dp

/** Acceptance tests of #727 on Check-in. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class CheckinFlingAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val stage by lazy {
    CursorLineStage(
      compose,
      CheckinTags.SCROLL,
      ApplicationProvider.getApplicationContext<Context>().getString(R.string.checkin_note_label),
      hasSetTextAction(),
    ) { note, onNote ->
      CheckinScreen(
        state = CheckinUiState(minutes = CheckinUiState.LONG_MINUTES, energy = 4, note = note),
        onMinutes = {},
        onEnergy = {},
        onToggleArea = {},
        onNote = onNote,
        onGenerate = {},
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
