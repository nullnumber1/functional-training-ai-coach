package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nullnumber1.aifit.core.ui.testing.LayoutMatrix
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/** Lines of "Finish workout" are centered in the button and stay off its round corners (#716). */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunToolbarWrappedLabelTest(
  private val fontScale: Float,
  private val localeTag: String,
  private val widthDp: Int,
) {
  @get:Rule val compose = createComposeRule()

  private var state by
    mutableStateOf(sampleAmrapState().copy(canFinishEarly = true, isLastBlock = true))

  @Test
  fun everyLineIsCentered() {
    render()
    assertLinesCentered()
  }

  /** The last block is removed in Adjust, so "Next block" becomes "Finish workout". */
  @Test
  fun theLabelThatReplacesNextBlockIsCentered() {
    state = state.copy(isLastBlock = false)
    render()
    state = state.copy(isLastBlock = true)
    compose.waitForIdle()
    assertLinesCentered()
  }

  private fun assertLinesCentered() {
    val button =
      compose.onAllNodesWithTag(RUN_TOOLBAR_ACTION_TAG).fetchSemanticsNodes().maxBy {
        it.boundsInRoot.left
      }
    val label = button.config[SemanticsProperties.Text].joinToString(" ") { it.text }
    val text = compose.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode()
    val results = mutableListOf<TextLayoutResult>()
    val laidOut = text.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
    assertEquals(true, laidOut, "the label has no layout")
    val layout = results.single()
    if (localeTag == "ru" && fontScale == 2f) {
      assertEquals(2, layout.lineCount, "the label does not wrap, so the check is vacuous")
    }

    val bounds = button.boundsInRoot
    val origin = text.boundsInRoot.topLeft - bounds.topLeft
    val outline =
      assertIs<Outline.Rounded>(
        ToolbarActionShape.createOutline(bounds.size, LayoutDirection.Ltr, compose.density),
      )
    val tolerance = with(compose.density) { 1.dp.toPx() }
    for (line in 0 until layout.lineCount) {
      val left = origin.x + layout.getLineLeft(line)
      val right = origin.x + layout.getLineRight(line)
      assertTrue(
        abs((left + right - bounds.width) / 2) <= tolerance,
        "line $line of \"$label\" at $left..$right is off the center of ${bounds.width} px",
      )
      // The line box of a one-line label is taller than its glyphs and touches the pill.
      if (layout.lineCount > 1) {
        val top = origin.y + layout.getLineTop(line)
        val bottom = origin.y + layout.getLineBottom(line)
        listOf(left, right).forEach { x ->
          listOf(top, bottom).forEach { y ->
            assertTrue(Offset(x, y) in outline.roundRect, "line $line crosses the edge at $x, $y")
          }
        }
      }
    }
  }

  private fun render() {
    compose.setContent {
      LayoutMatrix(fontScale, localeTag, widthDp).Content {
        AppTheme {
          Surface {
            RunToolbar(
              state = state,
              onStartPause = {},
              onNextBlock = {},
              onRoundTap = {},
              onFinish = {},
              modifier = Modifier.padding(horizontal = AppTheme.spacing.l),
            )
          }
        }
      }
    }
    compose.waitForIdle()
  }

  companion object {
    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{index}: {0} {1} {2}")
    fun configurations(): List<Array<Any>> =
      listOf(1.5f, 2f).flatMap { scale ->
        listOf("en", "ru").flatMap { locale ->
          listOf(360, 411).map { width -> arrayOf<Any>(scale, locale, width) }
        }
      }
  }
}
