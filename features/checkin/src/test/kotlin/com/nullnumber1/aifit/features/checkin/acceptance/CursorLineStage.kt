package com.nullnumber1.aifit.features.checkin.acceptance

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import com.nullnumber1.aifit.core.ui.testing.FadeEdge
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The height of a scroll-edge fade in the ticket. */
private val fadeHeight = 24.dp

/** How far from the edge of the viewport, or from the end of the fade, a line is placed. */
private val nudge = 1.dp
private const val KEYBOARD_FRAMES = 30
private const val SCROLL_ATTEMPTS = 3

/**
 * A text field inside the scroll container tagged [scrollTag], with a keyboard that is an inset of
 * the window. It moves the cursor as a user does and judges where the line of the cursor ends.
 */
internal class CursorLineStage(
  private val compose: ComposeContentTestRule,
  private val scrollTag: String,
  private val label: String,
  field: SemanticsMatcher,
  private val screen: @Composable (text: String, onText: (String) -> Unit) -> Unit,
) {
  /** A screen may measure a copy of its actions that is never placed. */
  private val field = field and SemanticsMatcher("is placed") { it.layoutInfo.isPlaced }
  private var keyboardPx by mutableStateOf(0)

  val text: String
    get() = fieldNode().config[SemanticsProperties.EditableText].text

  val scrolled: Float
    get() = range().value()

  val lastLine: Int
    get() = layout().lineCount - 1

  val selection: TextRange
    get() =
      checkNotNull(fieldNode().config.getOrNull(SemanticsProperties.TextSelectionRange)) {
        "setup: the field has no cursor"
      }

  fun open(text: String, show: (@Composable () -> Unit) -> Unit = { compose.setContent(it) }) {
    show { Host(text) }
    compose.waitForIdle()
  }

  @Composable
  private fun Host(initial: String) {
    var value by rememberSaveable { mutableStateOf(initial) }
    val insets =
      WindowInsetsCompat.Builder()
        .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, keyboardPx))
        .setVisible(WindowInsetsCompat.Type.ime(), keyboardPx > 0)
        .build()
    DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(insets)) {
      AppTheme { Surface { screen(value) { value = it } } }
    }
  }

  fun showKeyboard(height: Dp) {
    compose.runOnIdle { keyboardPx = px(height).toInt() }
    repeat(KEYBOARD_FRAMES) { compose.mainClock.advanceTimeByFrame() }
    compose.waitForIdle()
    val top = root().fetchSemanticsNode().size.height - keyboardPx
    assertTrue(viewport().bottom <= top + 1f, "setup: the form is under the keyboard")
  }

  fun hideKeyboard() = showKeyboard(0.dp)

  /**
   * Taps [line] and opens the keyboard. In the last line the cursor goes to the end of the text.
   */
  fun focusLine(line: Int, keyboard: Dp) {
    centerLine(line)
    tapLine(line)
    field().assertIsFocused()
    if (line == lastLine) {
      field().performTextInputSelection(TextRange(text.length))
      compose.waitForIdle()
    }
    showKeyboard(keyboard)
  }

  /** The tap lands in the first word of [line]. */
  fun tapLine(line: Int) {
    val target = wordInRoot(line)
    root().performTouchInput { click(target) }
    compose.waitForIdle()
    assertEquals(line, cursorLine(), "setup: the line of the cursor")
  }

  fun doubleTapLine(line: Int) {
    val target = wordInRoot(line)
    root().performTouchInput { doubleClick(target) }
    compose.waitForIdle()
  }

  /** From the end of the text to its first line. */
  fun walkUp(check: (String) -> Unit) = walk(lastLine downTo 1, Key.DirectionUp, -1, check)

  /** From the first line to the last one. */
  fun walkDown(check: (String) -> Unit) = walk(0 until lastLine, Key.DirectionDown, 1, check)

  fun pressUp() = press(Key.DirectionUp)

  fun pressLeft() = press(Key.DirectionLeft)

  fun type(typed: String) {
    field().performTextInput(typed)
    compose.waitForIdle()
  }

  /** The cursor stays at the end of the text. */
  fun replaceText(changed: String) {
    field().performTextReplacement(changed)
    compose.waitForIdle()
    assertEquals(TextRange(changed.length), selection, "setup: the cursor is at the end")
  }

  /** Brings [line] to the middle of the viewport, or as close to it as the form scrolls. */
  fun centerLine(line: Int) {
    val range = range()
    val wanted = lineInRoot(line).center.y - viewport().center.y
    val delta = wanted.coerceIn(-range.value(), range.maxValue() - range.value())
    if (abs(delta) > 1f) scrollBy(delta)
  }

  /** The whole [line] is inside the viewport, but the fade at [edge] covers it. */
  fun placeUnderFade(line: Int, edge: FadeEdge) = place(line, edge, px(nudge))

  /** The [line] is the last one that the fade at [edge] does not touch. */
  fun placeBesideFade(line: Int, edge: FadeEdge) = place(line, edge, px(fadeHeight + nudge))

  /** Clear of both fades; an edge without a fade, at the end of the scroll, may be touched. */
  fun assertCursorLineClear(where: String) {
    val line = lineInRoot(cursorLine())
    val visible = viewport()
    val range = range()
    val fade = px(fadeHeight)
    assertTrue(visible.height >= line.height + 2 * fade, "setup: no room for a clear line")
    val top = visible.top + if (range.value() > 0f) fade else 0f
    val bottom = visible.bottom - if (range.value() < range.maxValue()) fade else 0f
    assertTrue(
      line.top >= top - 1f && line.bottom <= bottom + 1f,
      "$where: the line of the cursor ${line.top}..${line.bottom} is not clear, free: " +
        "$top..$bottom, viewport: ${visible.top}..${visible.bottom}",
    )
  }

  /** For a viewport that cannot hold a line and both fades. */
  fun assertCursorLineInside(where: String) {
    val line = lineInRoot(cursorLine())
    val visible = viewport()
    assertTrue(
      visible.height >= line.height && visible.height < line.height + 2 * px(fadeHeight),
      "setup: the viewport of ${visible.height} px and the line of ${line.height} px",
    )
    assertTrue(
      line.top >= visible.top - 1f && line.bottom <= visible.bottom + 1f,
      "$where: the line of the cursor ${line.top}..${line.bottom} is cut, viewport: " +
        "${visible.top}..${visible.bottom}",
    )
  }

  private fun walk(lines: IntProgression, key: Key, step: Int, check: (String) -> Unit) {
    lines.forEach { line ->
      assertEquals(line, cursorLine(), "setup: the line before the key")
      press(key)
      assertEquals(line + step, cursorLine(), "setup: the key moves the cursor by one line")
      check("line ${line + step} of $lastLine")
    }
  }

  private fun press(key: Key) {
    field().performKeyInput { pressKey(key) }
    compose.waitForIdle()
  }

  private fun place(line: Int, edge: FadeEdge, inset: Float) {
    fun distance(): Float {
      val bounds = lineInRoot(line)
      return when (edge) {
        FadeEdge.Top -> bounds.top - viewport().top - inset
        FadeEdge.Bottom -> bounds.bottom - viewport().bottom + inset
      }
    }
    // A collapsing header changes the viewport while the content scrolls.
    repeat(SCROLL_ATTEMPTS) { if (abs(distance()) > 1f) scrollBy(distance()) }
    assertEquals(0f, distance(), 1f, "setup: line $line is placed at the $edge edge")
    val range = range()
    val faded = if (edge == FadeEdge.Top) range.value() > 0f else range.value() < range.maxValue()
    assertTrue(faded, "setup: the $edge edge has a fade")
  }

  private fun scrollBy(delta: Float) {
    scroll().performSemanticsAction(SemanticsActions.ScrollBy) { scroll ->
      assertTrue(scroll(0f, delta), "setup: the form scrolls")
    }
    compose.waitForIdle()
  }

  private fun field(): SemanticsNodeInteraction = compose.onNode(field)

  private fun fieldNode(): SemanticsNode = field().fetchSemanticsNode()

  private fun root(): SemanticsNodeInteraction =
    compose.onNode(isRoot() and hasAnyDescendant(field))

  private fun scroll(): SemanticsNodeInteraction =
    compose.onNodeWithTag(scrollTag, useUnmergedTree = true)

  private fun viewport(): Rect = scroll().fetchSemanticsNode().boundsInRoot

  private fun range() =
    scroll().fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]

  private fun cursorLine(): Int = layout().getLineForOffset(selection.end)

  private fun layout(): TextLayoutResult {
    val layouts = mutableListOf<TextLayoutResult>()
    val action = fieldNode().config[SemanticsActions.GetTextLayoutResult].action
    assertEquals(true, action?.invoke(layouts), "setup: the text is laid out")
    return layouts.single()
  }

  private fun lineInRoot(line: Int): Rect {
    val layout = layout()
    val bounds =
      Rect(
        layout.getLineLeft(line),
        layout.getLineTop(line),
        layout.getLineRight(line),
        layout.getLineBottom(line),
      )
    return bounds.translate(textStart())
  }

  private fun wordInRoot(line: Int): Offset {
    val layout = layout()
    val letter = layout.getBoundingBox(layout.getLineStart(line) + 2)
    return letter.center + textStart()
  }

  /**
   * The text starts 16 dp inside the outline. The label moves the outline down by half of its 16 sp
   * line, and a high label takes half of its height instead of the 16 dp.
   */
  private fun textStart(): Offset {
    val inField = hasText(label) and hasAnyAncestor(field)
    val inner = compose.onNode(inField, useUnmergedTree = true).fetchSemanticsNode()
    val padding = px(16.dp)
    val outline = with(compose.density) { 16.sp.toPx() / 2f }
    return fieldNode().positionInRoot +
      Offset(padding, outline + max(padding, inner.size.height / 2f))
  }

  private fun px(size: Dp): Float = with(compose.density) { size.toPx() }
}
