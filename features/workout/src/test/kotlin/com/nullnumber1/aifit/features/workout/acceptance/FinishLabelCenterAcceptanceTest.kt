package com.nullnumber1.aifit.features.workout.acceptance

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.testing.LayoutMatrix
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.run.ui.RUN_START_PAUSE_TAG
import com.nullnumber1.aifit.features.workout.run.ui.RUN_TOOLBAR_ACTION_TAG
import com.nullnumber1.aifit.features.workout.run.ui.RUN_TOOLBAR_OVERFLOW_TAG
import com.nullnumber1.aifit.features.workout.run.ui.RunPhase
import com.nullnumber1.aifit.features.workout.run.ui.RunToolbar
import com.nullnumber1.aifit.features.workout.run.ui.sampleAmrapState
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val FINISH_RU = "Завершить тренировку"
private const val FINISH_EN = "Finish workout"

/** The part of the font size that a capital letter takes above the baseline. */
private const val CAP_HEIGHT = 0.7f

/** Acceptance tests of #716, part 4: the wrapped "Finish workout" is centered in its button. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class FinishLabelCenterAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private var window by mutableStateOf(LayoutMatrix(1f, "en", PHONE))
  private var lastBlock by mutableStateOf(true)

  @Test
  fun `the wrapped Russian label is centered on a phone`() {
    show(LayoutMatrix(2f, "ru", PHONE))
    assertEquals(2, label(FINISH_RU).layout.lineCount, "setup: the label wraps")
    assertCentered(FINISH_RU)
  }

  @Test
  fun `the wrapped Russian label is centered in a narrow window`() {
    show(LayoutMatrix(2f, "ru", NARROW))
    assertTrue(label(FINISH_RU).layout.lineCount > 1, "setup: the label wraps")
    assertCentered(FINISH_RU)
  }

  @Test fun `every line is centered in both languages`() = forEveryWindow(::assertCentered)

  @Test
  fun `no line crosses the rounded edge`() = forEveryWindow { text ->
    val label = label(text)
    label.glyphBoxes().forEach { box ->
      listOf(box.topLeft, box.topRight, box.bottomLeft, box.bottomRight).forEach { corner ->
        assertTrue(
          corner.isInsidePill(label.button),
          "a line of \"$text\" $box crosses the edge of ${label.button} in $window",
        )
      }
    }
  }

  @Test
  fun `the label is whole, wraps between words and leaves room for the controls`() =
    forEveryWindow { text ->
      val layout = label(text).layout
      assertWhole(text, layout)
      repeat(layout.lineCount - 1) { line ->
        val end = layout.getLineEnd(line)
        assertTrue(text[end - 1] == ' ', "\"$text\" is broken at $end in $window")
      }
      listOf(RUN_START_PAUSE_TAG, RUN_TOOLBAR_OVERFLOW_TAG).forEach { tag ->
        val nodes = compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes()
        nodes.forEach { node ->
          val touch = with(node.layoutInfo.density) { AppTheme.sizes.touchTarget.toPx() }
          assertTrue(node.size.width >= touch - 1f, "$tag is ${node.size} in $window")
          assertTrue(node.size.height >= touch - 1f, "$tag is ${node.size} in $window")
        }
      }
    }

  @Test
  fun `one line labels stay centered`() {
    show(LayoutMatrix(1f, "en", PHONE))
    listOf("+1 round", FINISH_EN).forEach { text ->
      assertEquals(1, label(text).layout.lineCount, "setup: \"$text\" has one line")
      assertCentered(text)
    }
  }

  @Test
  fun `the label is centered when Next block becomes Finish workout`() {
    lastBlock = false
    show(LayoutMatrix(2f, "ru", PHONE))
    val finish = compose.onAllNodes(hasText(FINISH_RU)).fetchSemanticsNodes()
    assertTrue(finish.isEmpty(), "setup: the block is not the last one")

    compose.runOnIdle { lastBlock = true }
    compose.waitForIdle()

    assertCentered(FINISH_RU)
  }

  private fun forEveryWindow(check: (String) -> Unit) {
    show(window)
    for (locale in listOf("en", "ru")) {
      for (fontScale in listOf(1.5f, 2f)) {
        for (width in listOf(NARROW, PHONE)) {
          compose.runOnIdle { window = LayoutMatrix(fontScale, locale, width) }
          compose.waitForIdle()
          check(if (locale == "ru") FINISH_RU else FINISH_EN)
        }
      }
    }
  }

  /**
   * `hasVisualOverflow` is true for a line that fits when the paragraph is wider than the text, so
   * the lines are compared with the box of the text.
   */
  private fun assertWhole(text: String, layout: TextLayoutResult) {
    val last = layout.lineCount - 1
    assertFalse(layout.multiParagraph.didExceedMaxLines, "'$text' has too many lines in $window")
    assertEquals(text.length, layout.getLineEnd(last), "'$text' is cut at the end in $window")
    for (line in 0..last) {
      val width = layout.getLineRight(line) - layout.getLineLeft(line)
      assertTrue(width <= layout.size.width + 1f, "line $line of '$text' is cut in $window")
    }
    val height = layout.getLineBottom(last) - layout.getLineTop(0)
    assertTrue(height <= layout.size.height + 1f, "'$text' is cut in height in $window")
  }

  private fun assertCentered(text: String) {
    val label = label(text)
    val tolerance = with(label.node.layoutInfo.density) { 1.dp.toPx() }
    label.lines().forEach { line ->
      val shift = line.center.x - label.button.center.x
      assertTrue(
        abs(shift) <= tolerance,
        "a line of \"$text\" $line is $shift px off the center of ${label.button} in $window",
      )
    }
  }

  private fun show(first: LayoutMatrix) {
    window = first
    val running = sampleAmrapState()
    val finished = running.copy(timer = running.timer?.copy(phase = RunPhase.Finished))
    compose.setContent {
      window.Content {
        AppTheme {
          Surface {
            RunToolbar(
              state = finished.copy(isLastBlock = lastBlock),
              onStartPause = {},
              onNextBlock = {},
              onRoundTap = {},
              onFinish = {},
              // The run screen keeps the toolbar inside this horizontal padding.
              modifier = Modifier.padding(horizontal = AppTheme.spacing.l),
            )
          }
        }
      }
    }
    compose.waitForIdle()
  }

  private fun label(text: String): ShownLabel {
    val node =
      compose
        .onNode(
          hasText(text) and hasAnyAncestor(hasTestTag(RUN_TOOLBAR_ACTION_TAG)),
          useUnmergedTree = true,
        )
        .fetchSemanticsNode()
    val layouts = mutableListOf<TextLayoutResult>()
    val action = node.config[SemanticsActions.GetTextLayoutResult].action
    assertTrue(action?.invoke(layouts) == true, "setup: the text is laid out")
    val button =
      generateSequence(node.parent) { it.parent }
        .first {
          it.config.getOrNull(SemanticsProperties.TestTag) == RUN_TOOLBAR_ACTION_TAG
        }
    return ShownLabel(node, layouts.single(), button.boundsInRoot)
  }

  private class ShownLabel(
    val node: SemanticsNode,
    val layout: TextLayoutResult,
    val button: Rect,
  ) {
    /** The drawn lines, not the box of the text. */
    fun lines(): List<Rect> = boxes { line ->
      layout.getLineTop(line) to layout.getLineBottom(line)
    }

    fun glyphBoxes(): List<Rect> = boxes { line ->
      val style = layout.layoutInput.style
      val capital = with(layout.layoutInput.density) { style.fontSize.toPx() } * CAP_HEIGHT
      layout.getLineBaseline(line) - capital to layout.getLineBaseline(line)
    }

    private fun boxes(vertical: (Int) -> Pair<Float, Float>): List<Rect> {
      val origin = node.positionInRoot
      return (0 until layout.lineCount).map { line ->
        val (top, bottom) = vertical(line)
        Rect(layout.getLineLeft(line), top, layout.getLineRight(line), bottom).translate(origin)
      }
    }
  }

  /** The button is a pill: its ends are half circles. */
  private fun Offset.isInsidePill(pill: Rect): Boolean {
    val radius = minOf(pill.width, pill.height) / 2f
    val nearest =
      Offset(
        x.coerceIn(pill.left + radius, pill.right - radius),
        y.coerceIn(pill.top + radius, pill.bottom - radius),
      )
    return (this - nearest).getDistance() <= radius + 1f
  }

  private companion object {
    const val PHONE = 411
    const val NARROW = 360
  }
}
