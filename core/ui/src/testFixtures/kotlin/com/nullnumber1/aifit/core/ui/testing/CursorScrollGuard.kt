package com.nullnumber1.aifit.core.ui.testing

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** A point of a line that is inside its first word, from the left edge of the field. */
private val wordInset = 24.dp

/** The finger comes back this long after the tap, in another place, so it is no double tap. */
private const val AFTER_TAP_MS = 100L
private const val DRAG_STEPS = 20

/** The steps that surely pass the touch slop. */
private const val FIRST_STEPS = 4
private const val DRAG_START = 0.05f
private const val DRAG_SHARE = 0.85f

/** A finger that rests before it is lifted does not fling. */
private const val REST_STEPS = 5
private const val REST_STEP_MS = 50L

/**
 * Taps [line] of [field] in the middle of [viewport] and at once drags the content down until the
 * line is below the viewport. Fails when the screen then goes back to the cursor. [whileDragging]
 * gets the finished part of the drag, up to 1, for a keyboard that opens under the finger.
 * [textTop] is the distance from the top of the field to its text.
 */
fun ComposeTestRule.assertFingerScrollWinsOverCursor(
  field: SemanticsNodeInteraction,
  viewport: SemanticsNodeInteraction,
  line: Int,
  textTop: Dp = 0.dp,
  whileDragging: (Float) -> Unit = {},
) {
  bringLineToMiddle(field, viewport, line, textTop)
  val bounds = viewport.fetchSemanticsNode().boundsInRoot
  val target = lineInRoot(field, line, textTop)
  val inset = with(density) { wordInset.toPx() }
  val step = Offset(0f, bounds.height * DRAG_SHARE / DRAG_STEPS)
  viewport.performTouchInput {
    click(Offset(target.left + inset, target.center.y) - bounds.topLeft)
    advanceEventTime(AFTER_TAP_MS)
    down(Offset(bounds.width / 2f, bounds.height * DRAG_START))
    repeat(FIRST_STEPS) { moveBy(step) }
  }
  (FIRST_STEPS + 1..DRAG_STEPS).forEach { done ->
    runOnIdle { whileDragging(done / DRAG_STEPS.toFloat()) }
    waitForIdle()
    viewport.performTouchInput { moveBy(step) }
  }
  viewport.performTouchInput { repeat(REST_STEPS) { move(REST_STEP_MS) } }
  waitForIdle()
  check(cursorLine(field) == line) { "setup: the tap has not moved the cursor to line $line" }
  assertLineBelow(field, viewport, line, textTop, "under the finger")
  val left = scrollValue(viewport)

  viewport.performTouchInput { up() }
  waitForIdle()

  assertLineBelow(field, viewport, line, textTop, "after the finger")
  val now = scrollValue(viewport)
  check(now in left - 1f..left + 1f) { "The finger left the screen at $left, now it is at $now" }
}

/**
 * Fails when a move of the cursor changes the text that accessibility services read: they would
 * announce changed text and not the moved cursor.
 */
fun ComposeTestRule.assertCursorMoveKeepsAccessibleText(field: SemanticsNodeInteraction) {
  field.performTextInputSelection(TextRange(1))
  waitForIdle()
  val before = field.fetchSemanticsNode().config

  field.performTextInputSelection(TextRange(2))
  waitForIdle()

  val after = field.fetchSemanticsNode().config
  val cursor = after[SemanticsProperties.TextSelectionRange]
  check(cursor == TextRange(2)) { "The cursor is announced at $cursor" }
  // The whole annotated text: an annotation alone is a change for the services.
  val was = before[SemanticsProperties.EditableText]
  val now = after[SemanticsProperties.EditableText]
  check(was == now) { "The text has changed from $was to $now" }
}

private fun ComposeTestRule.bringLineToMiddle(
  field: SemanticsNodeInteraction,
  viewport: SemanticsNodeInteraction,
  line: Int,
  textTop: Dp,
) {
  waitForIdle()
  val middle = viewport.fetchSemanticsNode().boundsInRoot.center.y
  val distance = lineInRoot(field, line, textTop).center.y - middle
  viewport.performSemanticsAction(SemanticsActions.ScrollBy) {
    check(it(0f, distance)) { "setup: the screen does not scroll" }
  }
  waitForIdle()
}

private fun ComposeTestRule.assertLineBelow(
  field: SemanticsNodeInteraction,
  viewport: SemanticsNodeInteraction,
  line: Int,
  textTop: Dp,
  moment: String,
) {
  val top = lineInRoot(field, line, textTop).top
  val end = viewport.fetchSemanticsNode().boundsInRoot.bottom
  check(top >= end - 1f) { "$moment: line $line at $top is back above the edge at $end" }
}

private fun ComposeTestRule.lineInRoot(
  field: SemanticsNodeInteraction,
  line: Int,
  textTop: Dp,
): Rect {
  val layout = layoutOf(field)
  val origin = field.fetchSemanticsNode().positionInRoot
  val top = origin.y + with(density) { textTop.toPx() }
  return Rect(
    origin.x,
    top + layout.getLineTop(line),
    origin.x + layout.size.width,
    top + layout.getLineBottom(line),
  )
}

private fun cursorLine(field: SemanticsNodeInteraction): Int {
  val selection = field.fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]
  return layoutOf(field).getLineForOffset(selection.end)
}

private fun layoutOf(field: SemanticsNodeInteraction): TextLayoutResult {
  val layouts = mutableListOf<TextLayoutResult>()
  val action = field.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action
  check(action?.invoke(layouts) == true) { "The text of the field is not laid out" }
  return layouts.single()
}

private fun scrollValue(viewport: SemanticsNodeInteraction): Float =
  viewport.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
