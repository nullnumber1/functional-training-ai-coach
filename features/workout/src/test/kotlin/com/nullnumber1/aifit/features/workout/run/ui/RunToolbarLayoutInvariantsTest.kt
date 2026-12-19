package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.nullnumber1.aifit.core.ui.testing.LayoutMatrix
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
    render()
    compose.assertLayoutInvariants(compose.onRoot())

    // The finish action is the last action on the bar; reading its own text keeps the lookup
    // independent of the locale and of the string resources.
    val actions = compose.onAllNodesWithTag(RUN_TOOLBAR_ACTION_TAG).fetchSemanticsNodes()
    val finishButton = actions.maxBy { it.boundsInRoot.left }
    val label = finishButton.config[SemanticsProperties.Text].joinToString(" ") { it.text }
    val textNode = compose.onNodeWithText(label, useUnmergedTree = true)
    val textBounds = textNode.fetchSemanticsNode().boundsInRoot
    val buttonBounds = finishButton.boundsInRoot
    val toolbarBounds =
      compose.onNodeWithTag(RUN_TOOLBAR_SURFACE_TAG).fetchSemanticsNode().boundsInRoot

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

    val touchTarget = with(compose.density) { AppTheme.sizes.touchTarget.toPx() }
    assertTouchTarget(RUN_START_PAUSE_TAG, touchTarget, toolbarBounds)

    val overflow = compose.onAllNodesWithTag(RUN_TOOLBAR_OVERFLOW_TAG, useUnmergedTree = true)
    val overflowNodes = overflow.fetchSemanticsNodes()
    if (actions.size < LAST_BLOCK_ACTIONS) {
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

  private fun render() {
    val state = sampleAmrapState().copy(isLastBlock = true, canFinishEarly = true)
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
    assertEquals(true, laidOut)
    return results.single()
  }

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
      (LayoutMatrix.cases() + listOf(arrayOf<Any>(MAX_FONT_SCALE, "en-XA", NARROW_WIDTH_DP)))
        .distinctBy { it.toList() }

    private const val NARROW_WIDTH_DP = 320
    private const val MAX_FONT_SCALE = 2.0f
    private const val LAST_BLOCK_ACTIONS = 2
    private const val TOLERANCE_DP = 1
  }
}
