package com.nullnumber1.aifit.features.summary.acceptance

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalView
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
import androidx.test.core.app.ApplicationProvider
import com.nullnumber1.aifit.core.ui.testing.FadeEdge
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.robolectric.Shadows.shadowOf

/** The height of a scroll-edge fade in the ticket. */
private val fadeHeight = 24.dp

/** How far from the edge of the viewport, or from the end of the fade, a line is placed. */
private val nudge = 1.dp
private const val KEYBOARD_FRAMES = 30
private const val SCROLL_ATTEMPTS = 3

/** The finger comes back this long after the tap, in another place, so it is no double tap. */
private const val AFTER_TAP_MS = 100L
private const val DRAG_STEPS = 20

/** The part of the viewport that the finger passes. */
private const val DRAG_SHARE = 0.85f
private const val DRAG_START = 0.05f

/** A finger that rests before it is lifted does not fling. */
private const val REST_STEPS = 5
private const val REST_STEP_MS = 50L
private const val SETTLE_MS = 2_000L

/** The finger goes for the drag this long after the tap, inside the range of the record. */
private const val FLING_PAUSE_MS = 50L
private const val FLING_STEPS = 4

/** The drag passes a part of the free room under the field: the fling must not hide it alone. */
private const val FLING_ROOM_SHARE = 0.2f
private val longestFlingDrag = 24.dp
private val leastFlingRoom = 24.dp

/** What is left of a fling that nothing stops. */
private val restOfFling = 4.dp

/** The height that a rising keyboard gains in one frame: 300 dp in a quarter of a second. */
private val keyboardStep = 20.dp
private const val FLING_FRAMES = 60

/** What a screen reader hears about a text field: its text changed, or its cursor moved. */
internal data class FieldEvent(val textChanged: Boolean, val cursor: Int)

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
  private val fieldEvents = mutableListOf<FieldEvent>()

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
      ListenToFieldEvents()
      AppTheme { Surface { screen(value) { value = it } } }
    }
  }

  /** Every event of the screen passes its parent view on the way to the screen reader. */
  @Composable
  private fun ListenToFieldEvents() {
    val view = LocalView.current
    DisposableEffect(view) {
      val parent = view.parent as View
      parent.setAccessibilityDelegate(
        object : View.AccessibilityDelegate() {
          override fun onRequestSendAccessibilityEvent(
            host: ViewGroup,
            child: View,
            event: AccessibilityEvent,
          ): Boolean {
            when (event.eventType) {
              AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED ->
                fieldEvents += FieldEvent(textChanged = true, cursor = event.fromIndex)
              AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED ->
                fieldEvents += FieldEvent(textChanged = false, cursor = event.toIndex)
            }
            return super.onRequestSendAccessibilityEvent(host, child, event)
          }
        },
      )
      onDispose { parent.setAccessibilityDelegate(null) }
    }
  }

  /** Call it before [open]: without a running service the screen sends no events. */
  fun startScreenReader() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val manager = checkNotNull(context.getSystemService(AccessibilityManager::class.java))
    shadowOf(manager).setEnabledAccessibilityServiceList(listOf(AccessibilityServiceInfo()))
    shadowOf(manager).setEnabled(true)
  }

  /** The events that [action] sends to the screen reader. */
  fun fieldEventsOf(action: () -> Unit): List<FieldEvent> {
    deliverEvents()
    fieldEvents.clear()
    action()
    deliverEvents()
    return fieldEvents.toList()
  }

  private fun deliverEvents() {
    compose.waitForIdle()
    shadowOf(Looper.getMainLooper()).idle()
    compose.waitForIdle()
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

  /**
   * Taps [line] and at once drags the content down with a finger, until the line is below the
   * viewport. Returns the scroll position in which the finger rests.
   */
  fun tapLineAndDragAway(line: Int): Float {
    val target = wordInRoot(line)
    val area = viewport()
    val start = Offset(area.center.x, area.top + area.height * DRAG_START)
    val step = Offset(0f, area.height * DRAG_SHARE / DRAG_STEPS)
    root().performTouchInput {
      click(target)
      advanceEventTime(AFTER_TAP_MS)
      down(start)
      repeat(DRAG_STEPS) { moveBy(step) }
      repeat(REST_STEPS) { move(REST_STEP_MS) }
    }
    compose.waitForIdle()
    assertEquals(line, cursorLine(), "setup: the line of the cursor")
    assertCursorLineBelow("under the finger")
    return scrolled
  }

  fun liftFinger() {
    root().performTouchInput { up() }
    settle()
  }

  /** Gives a late scroll the time to happen. */
  fun settle() {
    compose.waitForIdle()
    compose.mainClock.advanceTimeBy(SETTLE_MS)
    compose.waitForIdle()
  }

  fun assertCursorLineBelow(where: String) {
    val line = lineInRoot(cursorLine())
    val visible = viewport()
    assertTrue(
      line.top >= visible.bottom - 1f,
      "$where: the screen went back to the line of the cursor ${line.top}..${line.bottom}, " +
        "viewport: ${visible.top}..${visible.bottom}",
    )
  }

  /**
   * The state of the record: the field had the focus before, the keyboard is closed with Back, and
   * the form stands as far down as it goes, or with the field in the middle.
   */
  fun focusAndCloseKeyboard(line: Int, keyboard: Dp) {
    focusLine(line, keyboard)
    hideKeyboard()
    centerLine(line)
  }

  /**
   * Taps [line] (twice with [doubleTap]) and flings the content down. Returns in the first frames
   * of the fling, and from then on the time stands still between the calls until [settle].
   */
  fun tapAndFling(line: Int, doubleTap: Boolean = false) {
    val before = drag(line, doubleTap, lift = true)
    compose.mainClock.advanceTimeByFrame()
    val lifted = scrolled
    compose.mainClock.advanceTimeByFrame()
    assertTrue(lifted < before, "setup: the finger did not move the form: $before, $lifted")
    assertTrue(scrolled < lifted, "setup: the form does not fling: $lifted, $scrolled")
    assertFieldVisible()
  }

  /** The keyboard covers the field under the finger, which then goes on and flings. */
  fun tapAndFlingUnderKeyboard(line: Int, keyboard: Dp) {
    drag(line, doubleTap = false, lift = false)
    assertFieldVisible()
    setKeyboard(keyboard)
    repeat(2) { compose.mainClock.advanceTimeByFrame() }
    assertFieldCovered()
    val step = Offset(0f, px(longestFlingDrag) / FLING_STEPS)
    root().performTouchInput {
      repeat(FLING_STEPS) { moveBy(step) }
      up()
    }
  }

  /** Opens the keyboard over a running fling, at once or [rising] in frames. */
  fun coverDuringFling(keyboard: Dp, rising: Boolean = false) {
    val from = scrolled
    val positions = mutableListOf(from)
    var height = if (rising) 0.dp else keyboard
    repeat(FLING_FRAMES) {
      if (rising && height < keyboard) height = minOf(height + keyboardStep, keyboard)
      setKeyboard(height)
      compose.mainClock.advanceTimeByFrame()
      positions += scrolled
    }
    assertNoReturn(positions)
    assertFieldCovered()
    assertTrue(
      positions.last() < from - px(restOfFling),
      "the keyboard cut the fling off: $positions",
    )
    assertStays()
  }

  /** The screen may go on in the direction of the finger, but not back. */
  fun assertFlingDoesNotReturn() {
    val positions = mutableListOf(scrolled)
    repeat(FLING_FRAMES) {
      compose.mainClock.advanceTimeByFrame()
      positions += scrolled
    }
    assertNoReturn(positions)
    assertStays()
  }

  fun keyboardDuringFling(height: Dp) {
    setKeyboard(height)
    repeat(2) { compose.mainClock.advanceTimeByFrame() }
  }

  /** As dictation does it: the text is replaced while the form still moves. */
  fun replaceTextDuringFling(changed: String) {
    field().performTextReplacement(changed)
    repeat(2) { compose.mainClock.advanceTimeByFrame() }
  }

  /** Lets the time run by itself again and gives a late return the time to happen. */
  private fun assertStays() {
    val stopped = scrolled
    compose.mainClock.autoAdvance = true
    settle()
    assertTrue(scrolled <= stopped + 1f, "the screen went back later: $stopped, $scrolled")
  }

  private fun assertNoReturn(positions: List<Float>) {
    val back = positions.zipWithNext().firstOrNull { (from, to) -> to > from + 1f }
    assertEquals(null, back, "the screen went back to the cursor: $positions")
  }

  /** Lifts the finger while it moves, so its speed is not lost. */
  private fun drag(line: Int, doubleTap: Boolean, lift: Boolean): Float {
    val target = wordInRoot(line)
    val area = viewport()
    val room = area.bottom - fieldNode().boundsInRoot.bottom
    assertTrue(room >= px(leastFlingRoom), "setup: only $room px are free under the field")
    val travel = minOf(room * FLING_ROOM_SHARE, px(longestFlingDrag))
    val start = Offset(area.center.x, area.top + area.height * DRAG_START)
    val before = scrolled
    assertTrue(before > px(longestFlingDrag) * 2, "setup: the form stands at its start: $before")
    compose.mainClock.autoAdvance = false
    root().performTouchInput {
      val step = Offset(0f, (viewConfiguration.touchSlop + travel) / FLING_STEPS)
      if (doubleTap) doubleClick(target) else click(target)
      advanceEventTime(FLING_PAUSE_MS)
      down(start)
      repeat(FLING_STEPS) { moveBy(step) }
      if (lift) up()
    }
    field().assertIsFocused()
    return before
  }

  private fun setKeyboard(height: Dp) {
    compose.runOnUiThread { keyboardPx = px(height).toInt() }
    compose.waitForIdle()
  }

  private fun assertFieldVisible() {
    val field = fieldNode()
    val bottom = field.positionInRoot.y + field.size.height
    assertTrue(bottom < viewport().bottom, "setup: the field left the screen before the keyboard")
  }

  private fun assertFieldCovered() {
    val field = fieldNode()
    val bottom = field.positionInRoot.y + field.size.height
    assertTrue(bottom > viewport().bottom, "the field is on the screen again, or was not covered")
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
    if (text.isEmpty()) return fieldNode().boundsInRoot.center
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
