package com.nullnumber1.aifit.features.checkin

import android.content.Context
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.features.checkin.acceptance.CursorLineStage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val WORD = "Deadlift"
private val keyboard = 300.dp

/** The whole note is shown here instead of the line with the cursor. */
private const val LOW_WINDOW = "en-w891dp-h411dp-land-xxhdpi"
private val lowKeyboard = 200.dp

/**
 * A keyboard that has just opened takes the word at the cursor into its composition. The text field
 * then asks to show its cursor, although the cursor has not moved (#727).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class CheckinComposingFlingTest {
  @get:Rule val compose = createComposeRule()

  private lateinit var view: View
  private val stage by lazy {
    CursorLineStage(
      compose,
      CheckinTags.SCROLL,
      ApplicationProvider.getApplicationContext<Context>().getString(R.string.checkin_note_label),
      hasSetTextAction(),
    ) { note, onNote ->
      val current = LocalView.current
      SideEffect { view = current }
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
  fun `a keyboard that composes the word at the cursor does not turn the fling back`() {
    stage.open(WORD)
    stage.focusAndCloseKeyboard(0, keyboard)
    stage.tapAndFling(0)
    val selection = stage.selection

    composeWord()
    stage.coverDuringFling(keyboard)

    assertEquals(WORD, stage.text, "setup: the text stays")
    assertEquals(selection, stage.selection, "setup: the cursor stays")
  }

  @Test
  @Config(qualifiers = LOW_WINDOW)
  fun `a keyboard that composes the word does not turn the fling back in a low window`() {
    stage.open(WORD)
    stage.focusAndCloseKeyboard(0, lowKeyboard)
    stage.tapAndFling(0)
    val selection = stage.selection

    composeWord()
    stage.coverDuringFling(lowKeyboard)

    assertWholeNoteFits()
    assertEquals(WORD, stage.text, "setup: the text stays")
    assertEquals(selection, stage.selection, "setup: the cursor stays")
  }

  /** The letter does not change the place of the field, only that of the cursor in it. */
  @Test
  @Config(qualifiers = LOW_WINDOW)
  fun `a letter typed during the fling brings the whole note back in a low window`() {
    stage.open(WORD)
    stage.focusAndCloseKeyboard(0, lowKeyboard)
    stage.tapAndFling(0)
    composeWord()
    stage.keyboardDuringFling(lowKeyboard)
    assertTrue(noteBottom() > viewport().bottom, "setup: the keyboard does not cover the note")

    compose.onNode(hasSetTextAction()).performTextInput("x")
    compose.mainClock.autoAdvance = true
    stage.settle()

    assertWholeNoteFits()
    assertEquals(WORD.length + 1, stage.text.length, "setup: the letter is typed")
    val top = note().positionInRoot.y
    assertTrue(
      top >= viewport().top - 1f && noteBottom() <= viewport().bottom + 1f,
      "the note $top..${noteBottom()} is not whole in ${viewport()}",
    )
  }

  private fun note() = compose.onNode(hasSetTextAction()).fetchSemanticsNode()

  private fun noteBottom() = note().positionInRoot.y + note().size.height

  private fun viewport() =
    compose
      .onNodeWithTag(CheckinTags.SCROLL, useUnmergedTree = true)
      .fetchSemanticsNode()
      .boundsInRoot

  private fun assertWholeNoteFits() =
    assertTrue(note().size.height <= viewport().height, "setup: the note does not fit whole")

  private fun composeWord() = compose.runOnUiThread {
    val connection = assertNotNull(view.onCreateInputConnection(EditorInfo()), "setup: no input")
    repeat(2) {
      assertTrue(connection.setComposingRegion(0, WORD.length), "setup: nothing is composed")
    }
  }
}
