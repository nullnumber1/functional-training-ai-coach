package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.testing.NoMagnifier
import com.nullnumber1.aifit.core.ui.testing.assertCursorLineClearOfFades
import com.nullnumber1.aifit.core.ui.testing.assertFingerScrollWinsOverCursor
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The line with the cursor in a scroll container with faded edges (#722). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class CursorInViewTest {
  @get:Rule val compose = createComposeRule()

  private val scroll = ScrollState(0)
  private val whole = BringIntoViewRequester()
  private lateinit var scope: CoroutineScope
  private var text by mutableStateOf(NOTE)
  private var viewportHeight by mutableStateOf(300.dp)
  private var above by mutableStateOf(0.dp)
  private lateinit var input: LimitedInput

  @Test
  fun `the line stays clear of the fades on the way up and down`() {
    show()
    field().performClick()

    (LINES downTo 0).plus(0..LINES).forEach { line ->
      moveTo(line)
      assertClear()
    }
  }

  @Test
  fun `a viewport without room for both fades still shows the whole line`() {
    show()
    field().performClick()
    moveTo(LINES)
    compose.runOnIdle { viewportHeight = 40.dp }

    (LINES downTo 0).forEach { line ->
      moveTo(line)
      val viewport = viewport().fetchSemanticsNode().boundsInRoot
      val top = field().fetchSemanticsNode().positionInRoot.y + lineHeight() * line
      assertTrue(
        top >= viewport.top - 1f && top + lineHeight() <= viewport.bottom + 1f,
        "line $line at $top is cut by $viewport",
      )
    }
  }

  @Test
  fun `a move inside the clear area does not scroll`() {
    show()
    field().performClick()
    moveTo(MIDDLE)
    val before = scroll.value

    moveTo(MIDDLE + 1)
    moveTo(MIDDLE)

    assertEquals(before, scroll.value)
  }

  @Test
  fun `a tap on the line with the cursor under the fade clears it`() {
    show()
    field().performClick()
    moveTo(MIDDLE)
    placeUnderTopFade(MIDDLE)
    val middle = lineHeight() / 2

    viewport().performTouchInput { click(Offset(1f, middle)) }

    assertClear()
  }

  @Test
  @Config(shadows = [NoMagnifier::class])
  fun `a double tap under the fade selects the word it hits`() {
    show()
    field().performClick()
    moveTo(LINES)
    placeUnderTopFade(MIDDLE)
    val middle = lineHeight() / 2

    viewport().performTouchInput { doubleClick(Offset(middle, middle)) }
    compose.waitForIdle()

    val start = offsetOf(MIDDLE)
    assertEquals(TextRange(start, start + "Line".length), selection())
    assertClear()
  }

  @Test
  fun `a scroll right after a tap does not go back to the cursor`() {
    show()
    field().performClick()
    moveTo(MIDDLE)
    scrollTo(0)
    val tapped = Offset(1f, lineHeight() * 2.5f)
    val far = px(250.dp).toFloat()

    viewport().performTouchInput {
      click(tapped)
      advanceEventTime(100)
      swipe(bottomCenter - Offset(0f, 1f), bottomCenter - Offset(0f, far), durationMillis = 100)
    }
    compose.waitForIdle()

    assertEquals(TextRange(offsetOf(2)), selection(), "setup: the tap has moved the cursor")
    val lineEnd = field().fetchSemanticsNode().positionInRoot.y + lineHeight() * 3
    assertTrue(lineEnd < viewport().fetchSemanticsNode().boundsInRoot.top, "back at $lineEnd")
  }

  @Test
  fun `a finger scroll wins while the viewport shrinks`() {
    show()

    compose.assertFingerScrollWinsOverCursor(field(), viewport(), LATE) {
      viewportHeight = 300.dp - 150.dp * it
    }
  }

  @Test
  fun `a fling after a tap goes on while the viewport shrinks`() {
    show()
    field().performClick()
    moveTo(LATE)
    val lineTop = lineHeight() * LATE
    scrollTo((lineTop - px(150.dp)).toInt())
    val target = Offset(1f, lineTop + lineHeight() / 2 - scroll.value)
    val flick = Offset(0f, px(80.dp).toFloat())
    compose.mainClock.autoAdvance = false

    viewport().performTouchInput {
      click(target)
      advanceEventTime(100)
      swipe(topCenter + Offset(0f, 1f), topCenter + flick, durationMillis = 50)
    }
    repeat(15) {
      compose.runOnIdle { viewportHeight -= 10.dp }
      compose.mainClock.advanceTimeByFrame()
    }
    compose.mainClock.autoAdvance = true
    compose.waitForIdle()

    assertEquals(TextRange(offsetOf(LATE)), selection(), "setup: the tap keeps the line")
    val top = field().fetchSemanticsNode().positionInRoot.y + lineTop
    val edge = viewport().fetchSemanticsNode().boundsInRoot.bottom
    assertTrue(top >= edge, "the line at $top is back above $edge")
  }

  @Test
  fun `a shrinking viewport keeps the line clear again after a finger scroll`() {
    show()
    field().performClick()
    moveTo(LATE)
    viewport().performTouchInput {
      down(center)
      repeat(5) { moveBy(Offset(0f, px(10.dp).toFloat())) }
      repeat(5) { move(50) }
      up()
    }
    placeUnderTopFade(LATE)
    scrollTo(scroll.value - px(200.dp))

    compose.runOnIdle { viewportHeight = 150.dp }

    assertClear()
  }

  @Test
  fun `the keyboard over a short field does not stop a fling after a tap`() {
    showShortField()
    flingAfterTap(fingerRests = false)
    val lifted = scroll.value

    compose.runOnIdle { viewportHeight = 100.dp }
    val positions =
      List(30) {
        compose.mainClock.advanceTimeByFrame()
        scroll.value
      }
    compose.mainClock.autoAdvance = true
    compose.waitForIdle()

    assertTrue(positions.last() < lifted - px(4.dp), "the fling is cut off at $positions")
    assertEquals(positions.sortedDescending(), positions, "the screen turned back")
    assertTrue(scroll.value <= positions.last(), "the screen went back later")
  }

  @Test
  fun `a keyboard that composes the word at the cursor does not turn a fling back`() {
    showShortField()
    flingAfterTap(fingerRests = false)
    val selection = selection()

    compose.runOnIdle { viewportHeight = 100.dp }
    composeWord()
    val positions =
      List(40) {
        compose.mainClock.advanceTimeByFrame()
        scroll.value
      }
    compose.mainClock.autoAdvance = true
    compose.waitForIdle()

    assertEquals("Line 0", text, "setup: the text stays")
    assertEquals(selection, selection(), "setup: the cursor stays")
    assertEquals(positions.sortedDescending(), positions, "the screen turned back")
    assertTrue(scroll.value <= positions.last(), "the screen went back later")
  }

  @Test
  fun `a letter typed during a fling brings the line back`() {
    showShortField()
    flingAfterTap(fingerRests = false)
    compose.runOnIdle { viewportHeight = 100.dp }
    composeWord()
    assertTrue(scroll.isScrollInProgress, "setup: the fling is over")

    field().performTextInput("x")
    compose.mainClock.autoAdvance = true
    compose.waitForIdle()

    assertEquals("Line 0x", text)
    assertClear()
  }

  @Test
  fun `a keyboard that opens after a short scroll does not go back to the field`() {
    showShortField()
    flingAfterTap(fingerRests = true)
    repeat(10) { compose.mainClock.advanceTimeByFrame() }
    val left = scroll.value

    compose.runOnIdle { viewportHeight = 100.dp }
    compose.mainClock.autoAdvance = true
    compose.waitForIdle()

    assertEquals(left, scroll.value)
  }

  @Test
  fun `the keyboard of a tap right after a scroll brings the field back`() {
    showShortField()
    flingAfterTap(fingerRests = true)
    repeat(10) { compose.mainClock.advanceTimeByFrame() }

    viewport().performTouchInput { click(shortField()) }
    compose.runOnIdle { viewportHeight = 100.dp }
    compose.mainClock.autoAdvance = true
    compose.waitForIdle()

    assertClear()
  }

  @Test
  fun `a viewport that shrinks long after a scroll brings a short field back`() {
    showShortField()
    flingAfterTap(fingerRests = true)
    compose.mainClock.autoAdvance = true
    compose.waitForIdle()

    compose.runOnIdle { viewportHeight = 100.dp }

    assertClear()
  }

  @Test
  fun `a move of the cursor is not a change of the text for accessibility`() {
    show()
    field().performClick()
    moveTo(1)
    val before = field().fetchSemanticsNode().config[SemanticsProperties.EditableText]

    moveTo(2)

    val after = field().fetchSemanticsNode().config[SemanticsProperties.EditableText]
    assertEquals(before, after)
    assertEquals(NOTE, after.text)
  }

  @Test
  fun `a shrinking viewport keeps the visible line clear`() {
    show()
    field().performClick()
    moveTo(MIDDLE)
    scrollTo(scroll.value - px(100.dp))

    compose.runOnIdle { viewportHeight = 150.dp }

    assertClear()
  }

  @Test
  fun `deleting most of the lines leaves the cursor clear`() {
    show()
    field().performClick()
    moveTo(LINES)

    field().performTextReplacement(NOTE.lines().take(3).joinToString("\n"))

    assertClear()
  }

  @Test
  fun `dragging the end of a selection does not go back to its start`() {
    show()
    field().performClick()
    moveTo(0)
    field().performTextInputSelection(TextRange(0, 1))
    scrollTo(scroll.maxValue)

    field().performTextInputSelection(TextRange(0, NOTE.length))
    compose.waitForIdle()

    assertEquals(scroll.maxValue, scroll.value)
  }

  @Test
  fun `a request for a whole control stops at the edge as before`() {
    show()

    compose.runOnIdle<Unit> { scope.launch { whole.bringIntoView() } }
    compose.waitForIdle()

    val control = compose.onNodeWithTag(CONTROL).fetchSemanticsNode()
    val viewport = viewport().fetchSemanticsNode().boundsInRoot
    assertEquals(viewport.bottom, control.positionInRoot.y + control.size.height, 1f)
  }

  private fun show() {
    compose.setContent {
      scope = rememberCoroutineScope()
      AppTheme {
        Surface {
          FormColumn(
            Modifier.height(viewportHeight)
              .fillMaxWidth()
              .fadeOverflowToColor(scroll.canScrollBackward, { Color.White }, fromTop = true)
              .fadeOverflowToColor(scroll.canScrollForward, { Color.White })
              .verticalScroll(scroll)
              .keepCursorClearOfFades(scroll)
              .testTag(VIEWPORT),
          ) {
            Spacer(Modifier.height(above))
            val input = rememberLimitedInput(text, maxLength = 1000) { text = it }
            SideEffect { this@CursorInViewTest.input = input }
            // The limited input still works with a text field value.
            @Suppress("DEPRECATION")
            BasicTextField(
              value = input.value,
              onValueChange = input.onValueChange,
              visualTransformation = input.followCursor,
              modifier = Modifier.fillMaxWidth().then(input.plainSemantics),
            )
            Spacer(
              Modifier.fillMaxWidth().height(100.dp).bringIntoViewRequester(whole).testTag(CONTROL),
            )
            Spacer(Modifier.height(200.dp))
          }
        }
      }
    }
    compose.waitForIdle()
  }

  /** One line in the middle of the viewport, with room to scroll on both sides. */
  private fun showShortField() {
    text = "Line 0"
    above = 600.dp
    show()
    scrollTo(px(480.dp))
  }

  private fun shortField(): Offset {
    val origin = viewport().fetchSemanticsNode().boundsInRoot.topLeft
    return field().fetchSemanticsNode().boundsInRoot.center - origin
  }

  /** Moves the content down and returns with the clock stopped; a finger that rests ends there. */
  private fun flingAfterTap(fingerRests: Boolean) {
    val target = shortField()
    val step = Offset(0f, px(10.dp).toFloat())
    compose.mainClock.autoAdvance = false
    viewport().performTouchInput {
      click(target)
      advanceEventTime(50)
      down(topCenter + Offset(0f, 1f))
      repeat(4) { moveBy(step) }
      if (fingerRests) repeat(5) { move(50) }
      up()
    }
    repeat(2) { compose.mainClock.advanceTimeByFrame() }
    val bottom = field().fetchSemanticsNode().boundsInRoot.bottom
    val viewport = viewport().fetchSemanticsNode().boundsInRoot
    assertTrue(bottom < viewport.bottom, "setup: the field left the screen without the keyboard")
    assertTrue(bottom > viewport.top + px(100.dp), "setup: the keyboard does not cover the field")
  }

  /** A keyboard reports its new composition, and then the same state once more. */
  private fun composeWord() =
    repeat(2) {
      compose.runOnIdle {
        input.onValueChange(input.value.copy(composition = TextRange(5, 6)))
      }
      compose.mainClock.advanceTimeByFrame()
    }

  private fun field() = compose.onNode(hasSetTextAction())

  private fun viewport() = compose.onNodeWithTag(VIEWPORT)

  private fun assertClear() = compose.assertCursorLineClearOfFades(field(), viewport())

  private fun moveTo(line: Int) {
    field().performTextInputSelection(TextRange(offsetOf(line)))
    compose.waitForIdle()
  }

  private fun selection(): TextRange =
    field().fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]

  private fun offsetOf(line: Int): Int = NOTE.lines().take(line).sumOf { it.length + 1 }

  private fun placeUnderTopFade(line: Int) {
    val lineTop = field().fetchSemanticsNode().positionInRoot.y + lineHeight() * line
    val viewportTop = viewport().fetchSemanticsNode().boundsInRoot.top
    scrollTo(scroll.value + (lineTop - viewportTop).toInt())
  }

  private fun scrollTo(value: Int) {
    compose.runOnIdle { scroll.dispatchRawDelta((value - scroll.value).toFloat()) }
    compose.waitForIdle()
  }

  private fun lineHeight(): Float = field().fetchSemanticsNode().size.height / (LINES + 1f)

  private fun px(value: Dp): Int = with(compose.density) { value.roundToPx() }

  private companion object {
    const val VIEWPORT = "viewport"
    const val CONTROL = "control"
    const val LINES = 24
    const val MIDDLE = 12
    const val LATE = 20
    val NOTE = (0..LINES).joinToString("\n") { "Line $it" }
  }
}
