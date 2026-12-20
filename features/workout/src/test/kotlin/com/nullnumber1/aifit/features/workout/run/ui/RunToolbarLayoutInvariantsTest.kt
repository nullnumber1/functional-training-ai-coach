package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.dp
import com.nullnumber1.aifit.core.ui.testing.LayoutMatrix
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The last-block toolbar keeps its finish label readable and its fixed controls on screen across
 * the font scale, locale and width matrix. Everything asserted here comes from the rendered tree:
 * the text layout, the button bounds and the toolbar bounds, never from the modifiers that produce
 * them.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunToolbarLayoutInvariantsTest(
  fontScale: Float,
  localeTag: String,
  widthDp: Int,
) {
  private val matrix = LayoutMatrix(fontScale, localeTag, widthDp)

  @get:Rule val compose = createComposeRule()

  /**
   * The last block shows "Finish workout" beside the clock and the overflow menu. At narrow widths
   * the round action moves into the menu, so both the wrapping action and the menu button share the
   * bar.
   */
  @Test
  fun lastBlockKeepsFinishWorkoutReadable() {
    val state = lastBlockState()
    render(state)

    val actions = compose.onAllNodesWithTag(RUN_TOOLBAR_ACTION_TAG).fetchSemanticsNodes()
    val finishButton =
      assertNotNull(actions.maxByOrNull { it.boundsInRoot.left }, "no toolbar action is rendered")
    val toolbarBounds =
      compose.onNodeWithTag(RUN_TOOLBAR_SURFACE_TAG).fetchSemanticsNode().boundsInRoot

    assertFinishLabelFits(finishButton, toolbarBounds)
    compose.assertLayoutInvariants(compose.onRoot())

    val touchTarget = with(compose.density) { AppTheme.sizes.touchTarget.toPx() }
    assertTouchTarget(RUN_START_PAUSE_TAG, touchTarget, toolbarBounds)
    assertOverflow(state, actions.size, touchTarget, toolbarBounds)
  }

  /** The finish label is the last action; its own text keeps the lookup locale-independent. */
  private fun assertFinishLabelFits(finishButton: SemanticsNode, toolbarBounds: Rect) {
    val label = finishButton.config[SemanticsProperties.Text].joinToString(" ") { it.text }
    val textNode = compose.onNodeWithText(label, useUnmergedTree = true)
    val textBounds = textNode.fetchSemanticsNode().boundsInRoot
    val buttonBounds = finishButton.boundsInRoot

    val layout = textLayout(textNode)
    assertFalse(
      layout.multiParagraph.didExceedMaxLines,
      "$label is cut after ${layout.lineCount} lines: $layout",
    )
    assertTrue(
      layout.size.width <= buttonBounds.width + tolerance() &&
        layout.size.height <= buttonBounds.height + tolerance(),
      "$label layout ${layout.size} does not fit its button $buttonBounds",
    )
    assertTrue(
      textBounds.isInside(buttonBounds),
      "$label at $textBounds does not fit its button $buttonBounds",
    )
    assertTrue(
      buttonBounds.isInside(toolbarBounds),
      "the $label button at $buttonBounds does not fit the toolbar $toolbarBounds",
    )
    if (matrix.isReportedPoint()) assertNeedsMoreThanTwoLines(layout, label)
  }

  private fun assertOverflow(
    state: RunUiState,
    visibleActions: Int,
    touchTarget: Float,
    toolbarBounds: Rect,
  ) {
    val overflowNodes =
      compose
        .onAllNodesWithTag(RUN_TOOLBAR_OVERFLOW_TAG, useUnmergedTree = true)
        .fetchSemanticsNodes()
    // The last block has the finish action plus the round action when rounds can be counted.
    val expectedActions = 1 + if (state.canCountRounds) 1 else 0
    if (visibleActions < expectedActions) {
      assertEquals(
        1,
        overflowNodes.size,
        "an action that does not fit must stay reachable in the overflow menu",
      )
    } else {
      assertTrue(
        overflowNodes.isEmpty(),
        "the overflow menu must not take space when every action fits",
      )
    }
    overflowNodes.forEach { node ->
      assertTrue(
        node.boundsInRoot.isInside(toolbarBounds),
        "the overflow button at ${node.boundsInRoot} does not fit the toolbar $toolbarBounds",
      )
      assertTrue(
        node.boundsInRoot.width >= touchTarget - tolerance() &&
          node.boundsInRoot.height >= touchTarget - tolerance(),
        "the overflow button keeps less than the touch target: ${node.boundsInRoot}",
      )
    }
  }

  private fun assertTouchTarget(tag: String, touchTarget: Float, toolbarBounds: Rect) {
    val bounds =
      compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    assertTrue(
      bounds.width >= touchTarget - tolerance() && bounds.height >= touchTarget - tolerance(),
      "$tag keeps less than the touch target: $bounds",
    )
    assertTrue(bounds.isInside(toolbarBounds), "$tag at $bounds does not fit $toolbarBounds")
  }

  private fun lastBlockState(): RunUiState =
    sampleAmrapState().copy(isLastBlock = true, canFinishEarly = true)

  private fun render(state: RunUiState) {
    compose.setContent {
      matrix.Content {
        AppTheme {
          Surface {
            RunToolbar(
              state = state,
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

  private fun textLayout(node: SemanticsNodeInteraction): TextLayoutResult {
    val results = mutableListOf<TextLayoutResult>()
    val laidOut =
      node.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
    assertTrue(laidOut == true, "the label node has no text layout result")
    return results.single()
  }

  /**
   * The ticket's cause: at the reported point the label needs more than the two lines the old cap
   * allowed. The text is measured again without a line cap, so the check does not depend on the
   * rendered maxLines.
   */
  private fun assertNeedsMoreThanTwoLines(layout: TextLayoutResult, label: String) {
    val input = layout.layoutInput
    val measurer =
      TextMeasurer(
        input.fontFamilyResolver,
        input.defaultLocaleList,
        input.density,
        input.layoutDirection,
        Int.MAX_VALUE,
      )
    val natural =
      measurer.measure(
        text = AnnotatedString(label),
        style = input.style,
        maxLines = Int.MAX_VALUE,
        constraints = input.constraints,
      )
    assertTrue(
      natural.lineCount > TWO_LINE_CAP,
      "$label needs ${natural.lineCount} lines at $matrix; the two-line cap is not the cause",
    )
  }

  private fun LayoutMatrix.isReportedPoint(): Boolean =
    fontScale == MAX_FONT_SCALE && localeTag == REPORTED_LOCALE && widthDp == NARROW_WIDTH_DP

  private fun Rect.isInside(other: Rect): Boolean {
    val slack = tolerance()
    return left >= other.left - slack &&
      right <= other.right + slack &&
      top >= other.top - slack &&
      bottom <= other.bottom + slack
  }

  private fun tolerance(): Float = with(compose.density) { TOLERANCE_DP.dp.toPx() }

  companion object {
    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{index}: {0}")
    fun configurations(): List<Array<Any>> =
      // The reported point runs in the fast matrix too, so a cheap gate still checks it.
      (LayoutMatrix.cases() +
          listOf(arrayOf<Any>(MAX_FONT_SCALE, REPORTED_LOCALE, NARROW_WIDTH_DP)))
        .distinctBy { it.toList() }

    private const val NARROW_WIDTH_DP = 320
    private const val MAX_FONT_SCALE = 2.0f
    private const val REPORTED_LOCALE = "en-XA"
    private const val TWO_LINE_CAP = 2
    private const val TOLERANCE_DP = 1
  }
}
