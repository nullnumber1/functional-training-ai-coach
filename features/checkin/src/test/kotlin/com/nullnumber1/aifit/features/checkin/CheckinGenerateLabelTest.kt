package com.nullnumber1.aifit.features.checkin

import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.nullnumber1.aifit.core.ui.testing.LayoutMatrix
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The icon and the label of Generate form one group: the icon sits next to the widest line of the
 * label, on its first line, and the group is centered in the pill.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class CheckinGenerateLabelTest(
  fontScale: Float,
  localeTag: String,
  widthDp: Int,
) {
  private val matrix = LayoutMatrix(fontScale, localeTag, widthDp)

  @get:Rule val compose = createComposeRule()

  @Test
  fun enabledIconAndLabelFormOneCenteredGroup() {
    render(CheckinUiState(minutes = CheckinUiState.LONG_MINUTES))
    compose.onNodeWithTag(CheckinTags.PINNED).assertIsEnabled()
    checkGroup()
  }

  @Test
  fun disabledIconAndLabelFormOneCenteredGroup() {
    render(CheckinUiState(minutes = null))
    compose.onNodeWithTag(CheckinTags.PINNED).assertIsNotEnabled()
    checkGroup()
  }

  private fun checkGroup() {
    val pill = tagged(CheckinTags.PINNED)
    val icon = tagged(CheckinTags.GENERATE_ICON).boundsInRoot
    val label = checkNotNull(pill.textNode()) { "Generate has no label" }
    val layout = label.textLayout()
    val lines = 0 until layout.lineCount
    val labelLeft = label.positionInRoot.x
    val start = labelLeft + lines.minOf { layout.getLineLeft(it) }
    val end = labelLeft + lines.maxOf { layout.getLineRight(it) }

    val gap = with(compose.density) { (start - icon.right).toDp() }
    assertTrue("the icon is $gap from the widest line", gap in 7.9.dp..12.1.dp)

    val tolerance = with(compose.density) { 1.dp.toPx() }
    val before = icon.left - pill.boundsInRoot.left
    val after = pill.boundsInRoot.right - end
    // Centering splits the difference: an offset of 1 dp changes the two margins by 2 dp.
    assertTrue(
      "the group is not centered: $before before, $after after",
      abs(before - after) / 2f <= tolerance,
    )

    val firstLine = label.positionInRoot.y + (layout.getLineTop(0) + layout.getLineBottom(0)) / 2f
    assertTrue(
      "the icon is not on the first line: icon ${icon.center.y}, line $firstLine",
      abs(icon.center.y - firstLine) <= tolerance,
    )

    val window = compose.onRoot().fetchSemanticsNode().size.height
    assertTrue(
      "pinned area takes ${pill.boundsInRoot.height / window} of the window",
      pill.boundsInRoot.height <= window * 0.25f,
    )
    compose.assertNoMidWordLineBreaks()
  }

  private fun tagged(tag: String): SemanticsNode =
    compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()

  private fun SemanticsNode.textNode(): SemanticsNode? =
    if (config.getOrNull(SemanticsActions.GetTextLayoutResult) != null) this
    else children.firstNotNullOfOrNull { it.textNode() }

  private fun SemanticsNode.textLayout(): TextLayoutResult {
    val layouts = mutableListOf<TextLayoutResult>()
    assertTrue(config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) == true)
    return layouts.single()
  }

  private fun render(state: CheckinUiState) {
    compose.setContent {
      matrix.Content {
        AppTheme {
          Surface {
            CheckinScreen(
              state = state,
              onMinutes = {},
              onEnergy = {},
              onToggleArea = {},
              onNote = {},
              onGenerate = {},
            )
          }
        }
      }
    }
    compose.waitForIdle()
  }

  companion object {
    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "font={0} locale={1} width={2}")
    fun configurations(): List<Array<Any>> =
      listOf(1f, 2f).flatMap { scale ->
        listOf("en", "ru").flatMap { locale ->
          listOf(360, 411).map { width -> arrayOf<Any>(scale, locale, width) }
        }
      }
  }
}
