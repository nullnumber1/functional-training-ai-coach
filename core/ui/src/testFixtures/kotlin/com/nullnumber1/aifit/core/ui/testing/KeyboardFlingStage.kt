package com.nullnumber1.aifit.core.ui.testing

import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import com.nullnumber1.aifit.core.ui.theme.AppTheme

private val keyboardHeight = 300.dp

/** The room between the field and the end of the viewport: the fling alone does not hide it. */
private val roomBelow = 80.dp

/** The drag and what a fling still needs after it. */
private val roomAbove = 72.dp

/** A point of the first word, from the corner of the text. */
private val wordInset = 12.dp

/** The finger comes back this long after the tap, in another place, so it is no double tap. */
private const val AFTER_TAP_MS = 50L
private const val DRAG_STEPS = 4
private val dragStep = 10.dp
private const val FLING_FRAMES = 30
private const val COMPOSED = 3

/** What is left of a fling that nothing stops. */
private val restOfFling = 4.dp

/**
 * A text field of one line inside a scrolling form, with a keyboard that is an inset of the window
 * (#727). [textInset] is the distance from the corner of the field to its text.
 */
class KeyboardFlingStage(
  private val compose: ComposeContentTestRule,
  private val field: SemanticsMatcher,
  private val textInset: Dp = 16.dp,
) {
  private var keyboardPx by mutableIntStateOf(0)
  private lateinit var view: View

  fun show(screen: @Composable () -> Unit) {
    compose.setContent {
      val insets =
        WindowInsetsCompat.Builder()
          .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, keyboardPx))
          .setVisible(WindowInsetsCompat.Type.ime(), keyboardPx > 0)
          .build()
      DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(insets)) {
        val current = LocalView.current
        SideEffect { view = current }
        AppTheme { Surface { screen() } }
      }
    }
    compose.waitForIdle()
    placeField()
  }

  /**
   * Flings the form down right after a tap, and the keyboard covers the field at once. With
   * [composing] it also takes the first letters into its composition, as a real one does.
   */
  fun assertKeyboardDoesNotStopFling(composing: Boolean = false) {
    tapAndFling()
    if (composing) composeWord()
    val from = scrolled()
    setKeyboard()
    val positions =
      List(FLING_FRAMES) {
        compose.mainClock.advanceTimeByFrame()
        scrolled()
      }
    compose.mainClock.autoAdvance = true
    compose.waitForIdle()
    val stopped = positions.last()
    check(positions == positions.sortedDescending()) { "The screen turned back: $positions" }
    check(stopped < from - px(restOfFling)) { "The fling from $from is cut off: $positions" }
    check(scrolled() <= stopped + 1f) { "The screen went back later: $stopped, ${scrolled()}" }
    check(fieldBottom() > viewport().bottom) { "The keyboard does not cover the field" }
  }

  /** The line with the cursor comes above the keyboard when nothing was scrolled. */
  fun assertTapBringsLineAboveKeyboard() {
    tap()
    compose.waitForIdle()
    setKeyboard()
    assertLineClear()
  }

  /** The line with the cursor comes back when the user types after the fling. */
  fun assertTypingAfterFlingBringsLineBack() {
    tapAndFling()
    setKeyboard()
    compose.mainClock.autoAdvance = true
    compose.waitForIdle()
    field().performTextInput("x")
    assertLineClear()
  }

  private fun composeWord() = compose.runOnUiThread {
    val connection = checkNotNull(view.onCreateInputConnection(EditorInfo())) { "setup: no input" }
    repeat(2) { check(connection.setComposingRegion(0, COMPOSED)) { "setup: not composed" } }
  }

  private fun tapAndFling() {
    compose.mainClock.autoAdvance = false
    tap()
    val start = viewport().topCenter + Offset(0f, 1f)
    root().performTouchInput {
      advanceEventTime(AFTER_TAP_MS)
      down(start)
      repeat(DRAG_STEPS) { moveBy(Offset(0f, dragStep.toPx())) }
      up()
    }
    repeat(2) { compose.mainClock.advanceTimeByFrame() }
    check(fieldBottom() < viewport().bottom) { "setup: the field left the screen by itself" }
  }

  private fun tap() {
    val node = field().fetchSemanticsNode()
    val inset = px(textInset + wordInset)
    val word = node.positionInRoot + Offset(inset, inset)
    root().performTouchInput { click(word) }
  }

  private fun setKeyboard() {
    compose.runOnUiThread { keyboardPx = px(keyboardHeight).toInt() }
    compose.waitForIdle()
  }

  private fun placeField() {
    val delta = fieldBottom() + px(roomBelow) - viewport().bottom
    form().performSemanticsAction(SemanticsActions.ScrollBy) { check(it(0f, delta)) }
    compose.waitForIdle()
    check(scrolled() > px(roomAbove)) { "setup: no room to fling the form: ${scrolled()}" }
    val room = viewport().bottom - fieldBottom()
    check(room > px(roomBelow) - 1f) { "setup: only $room px are free under the field" }
    check(room < px(keyboardHeight)) { "setup: the keyboard does not cover the field" }
  }

  private fun assertLineClear() =
    compose.assertCursorLineClearOfFades(field(), form(), textTop = textInset)

  private fun field(): SemanticsNodeInteraction = compose.onNode(field)

  /** The insets of the keyboard put the screen into a root of its own. */
  private fun root(): SemanticsNodeInteraction =
    compose.onNode(isRoot() and hasAnyDescendant(field))

  private fun fieldBottom(): Float {
    val node = field().fetchSemanticsNode()
    return node.positionInRoot.y + node.size.height
  }

  private fun form(): SemanticsNodeInteraction =
    compose.onAllNodes(hasScrollAction() and hasAnyDescendant(field)).onLast()

  private fun viewport(): Rect = form().fetchSemanticsNode().boundsInRoot

  private fun scrolled(): Float =
    form().fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

  private fun px(value: Dp): Float = with(compose.density) { value.toPx() }
}
