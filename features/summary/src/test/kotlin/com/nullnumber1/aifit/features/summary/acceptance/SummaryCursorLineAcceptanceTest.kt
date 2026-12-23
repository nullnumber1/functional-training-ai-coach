package com.nullnumber1.aifit.features.summary.acceptance

import android.content.Context
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.FREE_TEXT_MAX_LENGTH
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.ui.testing.FadeEdge
import com.nullnumber1.aifit.core.ui.testing.NoMagnifier
import com.nullnumber1.aifit.features.summary.BlockSummary
import com.nullnumber1.aifit.features.summary.DebriefCallbacks
import com.nullnumber1.aifit.features.summary.DebriefUiState
import com.nullnumber1.aifit.features.summary.R
import com.nullnumber1.aifit.features.summary.SummaryScreen
import com.nullnumber1.aifit.features.summary.SummaryTags
import com.nullnumber1.aifit.features.summary.SummaryUiState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val CURSOR_WINDOW = "w411dp-h891dp-xxhdpi"
private const val CURSOR_LINES = 25
private const val CURSOR_MIDDLE = 12

/** The form can scroll this note until [CURSOR_MIDDLE] is at the top, also without a keyboard. */
private const val LONG_NOTE_LINES = 50
private const val CURSOR_LATE = 20
private const val LOW_CURSOR_WINDOW = "en-w891dp-h411dp-land-xxhdpi"
private val cursorKeyboard = 300.dp

/** Leaves about 50 dp of the low window to the scrolled part. */
private val lowWindowKeyboard = 240.dp

/** Acceptance tests of #722 on Summary. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-$CURSOR_WINDOW")
class SummaryCursorLineAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val resources = ApplicationProvider.getApplicationContext<Context>().resources

  private val stage by lazy {
    CursorLineStage(
      compose,
      SummaryTags.SCROLL,
      resources.getString(R.string.summary_how_it_went),
      hasSetTextAction(),
    ) { note, onNote ->
      SummaryScreen(
        state = summary(note),
        onEffort = {},
        onBlockRating = { _, _ -> },
        onHowItWent = onNote,
        onDictate = {},
        onSave = {},
      )
    }
  }

  private val answerStage by lazy {
    CursorLineStage(
      compose,
      SummaryTags.SCROLL,
      resources.getString(R.string.summary_debrief_answer),
      hasTestTag(SummaryTags.DEBRIEF_QUESTION_ANSWER),
    ) { answer, onAnswer ->
      SummaryScreen(
        state = summary("Synthetic note"),
        onEffort = {},
        onBlockRating = { _, _ -> },
        onHowItWent = {},
        onDictate = {},
        onSave = {},
        debrief = DebriefUiState.Question("How many reps?", emptyList(), answer, 0),
        debriefCallbacks = answerCallbacks(onAnswer),
      )
    }
  }

  @Test fun `the cursor going up stays clear of the fades`() = assertClearGoingUp()

  @Test
  @Config(fontScale = 2f)
  fun `the cursor going up stays clear of the fades at double font`() = assertClearGoingUp()

  @Test
  @Config(qualifiers = "ru-$CURSOR_WINDOW")
  fun `the cursor going up stays clear of the fades in Russian`() = assertClearGoingUp()

  @Test
  @Config(qualifiers = "ru-$CURSOR_WINDOW", fontScale = 2f)
  fun `the cursor going up stays clear of the fades in Russian at double font`() =
    assertClearGoingUp()

  @Test fun `the cursor going down stays clear of the fades`() = assertClearGoingDown()

  @Test
  @Config(fontScale = 2f)
  fun `the cursor going down stays clear of the fades at double font`() = assertClearGoingDown()

  @Test
  @Config(qualifiers = "ru-$CURSOR_WINDOW")
  fun `the cursor going down stays clear of the fades in Russian`() = assertClearGoingDown()

  @Test
  @Config(qualifiers = "ru-$CURSOR_WINDOW", fontScale = 2f)
  fun `the cursor going down stays clear of the fades in Russian at double font`() =
    assertClearGoingDown()

  @Test
  @Config(qualifiers = LOW_CURSOR_WINDOW)
  fun `the line of the cursor is whole in a viewport too low for the fades`() {
    stage.open(note(CURSOR_LINES))
    stage.focusLine(stage.lastLine, lowWindowKeyboard)

    stage.walkUp(stage::assertCursorLineInside)
  }

  @Test
  fun `the cursor going up in the answer of the debrief stays clear of the fades`() {
    answerStage.open(note(CURSOR_LINES))
    answerStage.focusLine(answerStage.lastLine, cursorKeyboard)

    answerStage.walkUp(answerStage::assertCursorLineClear)
  }

  @Test
  fun `the cursor going down in the answer of the debrief stays clear of the fades`() {
    answerStage.open(note(CURSOR_LINES))
    answerStage.focusLine(0, cursorKeyboard)

    answerStage.walkDown(answerStage::assertCursorLineClear)
  }

  @Test
  fun `a line tapped under the top fade after Back ends clear of it`() =
    assertTappedLineClear(FadeEdge.Top)

  @Test
  fun `a line tapped under the bottom fade after Back ends clear of it`() =
    assertTappedLineClear(FadeEdge.Bottom)

  @Test
  fun `the first move of the cursor in a restored note stays clear of the fade`() {
    val restoration = StateRestorationTester(compose)
    stage.open(note(LONG_NOTE_LINES)) { restoration.setContent(it) }
    stage.focusLine(stage.lastLine, cursorKeyboard)
    stage.hideKeyboard()

    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()
    assertEquals(note(LONG_NOTE_LINES), stage.text, "setup: the note is restored")
    stage.focusLine(CURSOR_MIDDLE, cursorKeyboard)
    stage.placeBesideFade(CURSOR_MIDDLE, FadeEdge.Top)
    stage.pressUp()

    stage.assertCursorLineClear("the first move")
  }

  @Test
  @Config(shadows = [NoMagnifier::class])
  fun `a word selected by a double tap under the fade ends clear of it`() {
    openAt(CURSOR_MIDDLE, LONG_NOTE_LINES)
    stage.placeUnderFade(CURSOR_MIDDLE - 2, FadeEdge.Top)

    stage.doubleTapLine(CURSOR_MIDDLE - 2)

    assertTrue(!stage.selection.collapsed, "no word is selected")
    stage.assertCursorLineClear("the selected word")
  }

  @Test
  fun `the cursor stays clear after many lines are deleted at once`() {
    openAt(CURSOR_LINES - 1)

    stage.replaceText(note(CURSOR_MIDDLE))

    stage.assertCursorLineClear("after the deletion")
  }

  @Test
  fun `typing at the end of a visible line does not move the screen`() {
    openAt(CURSOR_LINES - 1)
    stage.centerLine(CURSOR_LINES - 1)
    stage.assertCursorLineClear("before typing")
    val before = stage.scrolled

    stage.type("0")

    assertEquals(before, stage.scrolled, 1f, "the screen moved")
  }

  @Test
  fun `a tap on a clear line does not move the screen`() {
    openAt(CURSOR_MIDDLE)
    stage.centerLine(CURSOR_MIDDLE)
    val before = stage.scrolled

    stage.tapLine(CURSOR_MIDDLE + 2)

    stage.assertCursorLineClear("the tapped line")
    assertEquals(before, stage.scrolled, 1f, "the screen moved")
  }

  @Test
  fun `the counter and the pinned button stay while the cursor moves`() {
    openAt(CURSOR_LINES - 1)
    val button = pinnedBounds()

    stage.walkUp { assertEquals(button, pinnedBounds(), "$it: the pinned button") }
    stage.type("0")

    assertEquals(button, pinnedBounds(), "the pinned button after typing")
    val length = stage.text.length
    assertEquals(note(CURSOR_LINES).length + 1, length)
    val counter =
      resources.getQuantityString(
        R.plurals.summary_how_it_went_length,
        length,
        length,
        FREE_TEXT_MAX_LENGTH,
      )
    val found = compose.onAllNodes(hasText(counter), useUnmergedTree = true)
    assertEquals(1, found.fetchSemanticsNodes().size, "the counter $counter")
  }

  @Test
  fun `a finger that scrolls right after a tap in the note keeps the screen`() {
    openAt(0)
    stage.centerLine(CURSOR_LATE)

    val left = stage.tapLineAndDragAway(CURSOR_LATE)
    stage.liftFinger()

    assertEquals(left, stage.scrolled, 1f, "the screen moved after the finger")
    stage.assertCursorLineBelow("after the finger")
  }

  @Test
  fun `a finger that scrolls while the keyboard opens keeps the screen`() {
    stage.open(note(CURSOR_LINES))
    stage.centerLine(CURSOR_LATE)

    val left = stage.tapLineAndDragAway(CURSOR_LATE)
    stage.liftFinger()
    stage.showKeyboard(cursorKeyboard)
    stage.settle()

    assertEquals(left, stage.scrolled, 1f, "the screen moved after the keyboard")
    stage.assertCursorLineBelow("after the keyboard")
  }

  @Test
  fun `a screen reader hears a moved cursor and no changed text`() {
    stage.startScreenReader()
    openAt(CURSOR_MIDDLE, LONG_NOTE_LINES)
    stage.placeBesideFade(CURSOR_MIDDLE, FadeEdge.Top)

    assertOnlyCursorHeard("up") { stage.pressUp() }
    assertOnlyCursorHeard("left") { stage.pressLeft() }
    assertOnlyCursorHeard("a tap") { stage.tapLine(CURSOR_MIDDLE + 1) }

    val typing = stage.fieldEventsOf { stage.type("0") }
    assertTrue(typing.any { it.textChanged }, "typed text is not heard: $typing")
  }

  private fun assertOnlyCursorHeard(move: String, action: () -> Unit) {
    val events = stage.fieldEventsOf(action)
    assertEquals(emptyList(), events.filter { it.textChanged }, "$move: the text did not change")
    assertEquals(stage.selection.end, events.lastOrNull()?.cursor, "$move: the cursor is heard")
  }

  private fun assertClearGoingUp() {
    openAt(CURSOR_LINES - 1)
    stage.walkUp(stage::assertCursorLineClear)
  }

  private fun assertClearGoingDown() {
    openAt(0)
    stage.walkDown(stage::assertCursorLineClear)
  }

  private fun assertTappedLineClear(edge: FadeEdge) {
    openAt(0, if (edge == FadeEdge.Top) LONG_NOTE_LINES else CURSOR_LINES)
    stage.hideKeyboard()
    stage.placeUnderFade(CURSOR_MIDDLE, edge)

    stage.tapLine(CURSOR_MIDDLE)
    stage.showKeyboard(cursorKeyboard)

    stage.assertCursorLineClear("the tapped line")
  }

  private fun openAt(line: Int, lines: Int = CURSOR_LINES) {
    stage.open(note(lines))
    assertEquals(lines - 1, stage.lastLine, "setup: no line of the note is wrapped")
    stage.focusLine(line, cursorKeyboard)
  }

  private fun pinnedBounds() =
    compose.onNodeWithTag(SummaryTags.PINNED).fetchSemanticsNode().boundsInRoot

  /** Every line starts with the same word, so a tap at one place always finds it. */
  private fun note(lines: Int): String {
    val word = if (resources.configuration.locales[0].language == "ru") "Становая" else "Deadlift"
    return List(lines) { "$word ${it + 10}" }.joinToString("\n")
  }

  private fun summary(note: String) =
    SummaryUiState(
      workoutTitle = "Full body",
      blocks = List(3) { BlockSummary("Block $it", BlockRating.Ok, BlockKind.Strength) },
      effort = 8,
      howItWent = note,
    )

  private fun answerCallbacks(onAnswer: (String) -> Unit) =
    DebriefCallbacks(
      onContinue = {},
      onAnswer = onAnswer,
      onSend = {},
      onEnough = {},
      onKgChanged = { _, _ -> },
      onRowEdited = { _, _ -> },
      onRetry = {},
      onSaveWithoutDetails = {},
      onSave = {},
      onDictate = {},
    )
}
