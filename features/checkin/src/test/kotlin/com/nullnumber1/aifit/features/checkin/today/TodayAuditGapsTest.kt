package com.nullnumber1.aifit.features.checkin.today

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.ui.R as CoreR
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import com.nullnumber1.aifit.features.checkin.R
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Node-bounds and alignment checks for the Today UI audit of 11 December. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class TodayAuditGapsTest {
  @get:Rule val compose = createComposeRule()

  private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
  private val originalScale = animatorDurationScale(resolver)

  @Before
  fun pinMotion() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
  }

  @After
  fun restoreMotion() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, originalScale)
  }

  // Item 1: en/ru at fontScale 1, 1.5, 1.75 and 2 on both w360dp and w411dp.
  @Test
  @Config(qualifiers = "en-w360dp-h800dp-xxhdpi")
  fun `item 1 en w360 font 1 block row`() = checkBlockChip(inline = true)

  @Test
  @Config(qualifiers = "en-w360dp-h800dp-xxhdpi", fontScale = 1.5f)
  fun `item 1 en w360 font 1 5 block row`() = checkBlockChip(inline = true)

  @Test
  @Config(qualifiers = "en-w360dp-h800dp-xxhdpi", fontScale = 1.75f)
  fun `item 1 en w360 font 1 75 block row`() = checkBlockChip(inline = false)

  @Test
  @Config(qualifiers = "en-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `item 1 en w360 font 2 block row`() = checkBlockChip(inline = false)

  @Test fun `item 1 en w411 font 1 block row`() = checkBlockChip(inline = true)

  @Test
  @Config(fontScale = 1.5f)
  fun `item 1 en w411 font 1 5 block row`() = checkBlockChip(inline = true)

  @Test
  @Config(fontScale = 1.75f)
  fun `item 1 en w411 font 1 75 block row`() = checkBlockChip(inline = true)

  @Test
  @Config(fontScale = 2f)
  fun `item 1 en w411 font 2 block row`() = checkBlockChip(inline = true)

  @Test
  @Config(qualifiers = "ru-w360dp-h800dp-xxhdpi")
  fun `item 1 ru w360 font 1 block row`() = checkBlockChip(inline = true)

  @Test
  @Config(qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 1.5f)
  fun `item 1 ru w360 font 1 5 block row`() = checkBlockChip(inline = false)

  @Test
  @Config(qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 1.75f)
  fun `item 1 ru w360 font 1 75 block row`() = checkBlockChip(inline = false)

  @Test
  @Config(qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `item 1 ru w360 font 2 block row`() = checkBlockChip(inline = false)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `item 1 ru w411 font 1 block row`() = checkBlockChip(inline = true)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1.5f)
  fun `item 1 ru w411 font 1 5 block row`() = checkBlockChip(inline = true)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1.75f)
  fun `item 1 ru w411 font 1 75 block row`() = checkBlockChip(inline = false)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 1 ru w411 font 2 block row`() = checkBlockChip(inline = false)

  private fun checkBlockChip(inline: Boolean) {
    renderReady()
    val name = label(BlockKind.Warmup.labelRes())
    val chip =
      context.getString(
        CoreR.string.value_with_unit,
        "3",
        context.resources.getQuantityString(CoreR.plurals.stat_unit_exercises, 3, 3),
      )
    scrollToBlocks()
    val row =
      compose
        .onAllNodesWithTag(BlockRowTags.ROOT, useUnmergedTree = true)[0]
        .fetchSemanticsNode()
        .boundsInRoot
    val title = text(name)
    val format = text(label(BlockFormat.Flow.labelRes()))
    val dose = textByDescription(chip)
    assertWordsWhole(name)
    assertGap(title.boundsInRoot, dose.boundsInRoot, "block name and dose chip")
    assertGap(format.boundsInRoot, dose.boundsInRoot, "block format and dose chip")
    assertChipPlacement(
      inline,
      row,
      title.boundsInRoot,
      format.boundsInRoot,
      dose.boundsInRoot,
      px(1.dp),
    )
    if (inline) {
      val icon =
        compose
          .onAllNodes(hasTestTag(BlockRowTags.ICON) and placed, useUnmergedTree = true)[0]
          .fetchSemanticsNode()
          .boundsInRoot
      assertTrue(
        "leading icon is not vertically centered: $icon, $row",
        abs(icon.center.y - row.center.y) <= px(1.dp),
      )
    }
  }

  // A three-line block row aligns its leading icon with the first text line, as Material 3 does.
  @Test
  @Config(qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `three line block row top aligns leading icon with name`() {
    renderReady()
    scrollToBlocks()
    val icon =
      compose
        .onAllNodes(hasTestTag(BlockRowTags.ICON) and placed, useUnmergedTree = true)[0]
        .fetchSemanticsNode()
        .boundsInRoot
    val title = text(label(BlockKind.Warmup.labelRes())).boundsInRoot
    assertTrue(
      "leading icon top ${icon.top} does not match name top ${title.top}",
      abs(icon.top - title.top) <= px(1.dp),
    )
  }

  // The chip fits beside a short name, but a two-word format label wraps: that still makes three
  // lines, so the leading icon must follow the first text line instead of staying centered. The
  // required width reproduces the narrow text column of a longer label or a narrower window.
  @Test
  @Config(qualifiers = "ru-w320dp-h800dp-xxhdpi", fontScale = 2f)
  fun `wrapped format label top aligns leading icon with name`() {
    compose.setContent {
      AppTheme {
        Surface {
          Column(modifier = Modifier.requiredWidth(395.dp)) {
            BlockRow(block = BlockLine(BlockKind.Metcon, BlockFormat.ForTime, 3))
          }
        }
      }
    }
    compose.waitForIdle()
    val name = label(BlockKind.Metcon.labelRes())
    val format = label(BlockFormat.ForTime.labelRes())
    assertTrue("name wrapped to ${layoutOf(name).lineCount} lines", layoutOf(name).lineCount == 1)
    assertTrue(
      "format wrapped to ${layoutOf(format).lineCount} lines",
      layoutOf(format).lineCount == 2,
    )
    val icon =
      compose
        .onAllNodes(hasTestTag(BlockRowTags.ICON) and placed, useUnmergedTree = true)[0]
        .fetchSemanticsNode()
        .boundsInRoot
    val title = text(name).boundsInRoot
    assertTrue(
      "leading icon top ${icon.top} does not match name top ${title.top}",
      abs(icon.top - title.top) <= px(1.dp),
    )
  }

  private fun scrollToBlocks() {
    // At larger font sizes the block rows sit below the fold; bring them into view so the whole
    // first row is inside the viewport and its bounds are not clipped.
    listOf(3, 2).forEach { count ->
      compose
        .onNode(
          hasContentDescription(
            context.getString(
              CoreR.string.value_with_unit,
              count.toString(),
              context.resources.getQuantityString(
                CoreR.plurals.stat_unit_exercises,
                count,
                count,
              ),
            ),
          ) and placed,
          useUnmergedTree = true,
        )
        .performScrollTo()
    }
  }

  private fun assertChipPlacement(
    inline: Boolean,
    row: Rect,
    title: Rect,
    format: Rect,
    dose: Rect,
    tolerance: Float,
  ) {
    // The text column starts after the leading icon in both layouts, never under it.
    val iconEnd = row.left + px(AppTheme.spacing.l) + px(AppTheme.sizes.shapedIcon)
    assertTrue("text column starts under the icon: $title, $iconEnd", title.left > iconEnd)
    assertTrue(
      "name and format do not share the text column: $title, $format",
      abs(title.left - format.left) <= tolerance,
    )
    if (inline) {
      val rowEnd = row.right - px(AppTheme.spacing.l)
      assertTrue("chip is not trailing: $dose, $rowEnd", abs(dose.right - rowEnd) <= tolerance)
      assertTrue(
        "chip is not vertically centered: $dose, $row",
        abs(dose.center.y - row.center.y) <= tolerance,
      )
    } else {
      assertTrue(
        "wrapped chip does not start at the text column: $dose, $title",
        abs(dose.left - title.left) <= tolerance,
      )
      assertTrue(
        "wrapped chip is not below the format line: $dose, $format",
        dose.top >= format.bottom - tolerance,
      )
    }
  }

  // Item 2: wrapped lines in a centered column are centered on both empty and error states.
  @Test
  fun `item 2 English normal font no workout lines centered`() =
    checkCenteredLines(noWorkout = true)

  @Test
  @Config(fontScale = 2f)
  fun `item 2 English double font no workout lines centered`() =
    checkCenteredLines(noWorkout = true)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `item 2 Russian normal font no workout lines centered`() =
    checkCenteredLines(noWorkout = true)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 2 Russian double font no workout lines centered`() =
    checkCenteredLines(noWorkout = true)

  @Test
  @Config(qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `item 2 narrow screen no workout lines centered`() = checkCenteredLines(noWorkout = true)

  @Test
  fun `item 2 English normal font error body lines centered`() =
    checkCenteredLines(noWorkout = false)

  @Test
  @Config(fontScale = 2f)
  fun `item 2 English double font error body lines centered`() =
    checkCenteredLines(noWorkout = false)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `item 2 Russian normal font error body lines centered`() =
    checkCenteredLines(noWorkout = false)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 2 Russian double font error body lines centered`() =
    checkCenteredLines(noWorkout = false)

  private fun checkCenteredLines(noWorkout: Boolean) {
    val value =
      if (noWorkout) quantity(R.plurals.today_last_workout_days, 5)
      else label(R.string.today_read_error_body)
    if (noWorkout) renderReady(next = null) else renderError()
    text(value)
    val layout = layoutOf(value)
    if (compose.density.fontScale >= 2f && russian()) {
      assertTrue("'$value' did not wrap at double font size", layout.lineCount >= 2)
    }
    // Centered lines share one middle; start-aligned lines share their left edge instead.
    val centers =
      (0 until layout.lineCount).map { line ->
        (layout.getLineLeft(line) + layout.getLineRight(line)) / 2f
      }
    val tolerance = px(1.dp)
    centers.forEachIndexed { line, center ->
      assertTrue(
        "line $line of '$value' is not centered: $centers",
        abs(center - centers.first()) <= tolerance,
      )
    }
  }

  private fun renderReady(next: NextWorkoutUi? = nextWorkout) {
    val state = TodayUiState.Ready(next, 5, false, null, DayPart.Evening)
    compose.setContent {
      AppTheme { Surface { TodayScreen(state, {}, {}, {}, {}, {}) } }
    }
    compose.waitForIdle()
  }

  private fun renderError() {
    compose.setContent {
      AppTheme { Surface { TodayScreen(TodayUiState.Error, {}, {}, {}, {}, {}) } }
    }
    compose.waitForIdle()
  }

  private val nextWorkout =
    NextWorkoutUi(
      "synthetic-workout",
      "Air Runner Intervals",
      45,
      listOf(
        BlockLine(BlockKind.Warmup, BlockFormat.Flow, 3),
        BlockLine(BlockKind.Strength, BlockFormat.Sets, 2),
        BlockLine(BlockKind.Metcon, BlockFormat.Intervals, 4),
      ),
      false,
    )

  private val context: Context = ApplicationProvider.getApplicationContext()

  // The block row measures an unplaced copy of itself; only the placed nodes are on screen.
  private val placed = SemanticsMatcher("is placed") { it.layoutInfo.isPlaced }

  private fun label(resId: Int): String = context.getString(resId)

  private fun quantity(id: Int, count: Int): String =
    context.resources.getQuantityString(id, count, count)

  private fun text(value: String): SemanticsNode {
    val nodes =
      compose.onAllNodes(hasText(value) and placed, useUnmergedTree = true).fetchSemanticsNodes()
    val node = nodes.maxByOrNull { it.boundsInRoot.height }!!
    assertTrue(
      "text '$value' is outside the viewport: ${nodes.map { it.boundsInRoot }}",
      node.boundsInRoot.height > 0f,
    )
    return node
  }

  private fun textByDescription(value: String): SemanticsNode {
    val node =
      compose
        .onNode(hasContentDescription(value) and placed, useUnmergedTree = true)
        .fetchSemanticsNode()
    assertTrue("chip '$value' is outside the viewport", node.boundsInRoot.height > 0f)
    return node
  }

  private fun layoutOf(value: String): TextLayoutResult {
    val node =
      compose.onAllNodes(hasText(value) and placed, useUnmergedTree = true)[0].fetchSemanticsNode()
    val results = mutableListOf<TextLayoutResult>()
    assertTrue(
      "no text layout for $value",
      node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results) == true,
    )
    return results.single()
  }

  private fun assertGap(first: Rect, second: Rect, name: String) {
    assertFalse("$name overlap: $first, $second", first.overlaps(second))
    val horizontal =
      if (first.right <= second.left) second.left - first.right
      else if (second.right <= first.left) first.left - second.right else 0f
    val vertical =
      if (first.bottom <= second.top) second.top - first.bottom
      else if (second.bottom <= first.top) first.top - second.bottom else 0f
    assertTrue(
      "$name gap ${max(horizontal, vertical)} is below ${AppTheme.spacing.xs}",
      max(horizontal, vertical) >= px(AppTheme.spacing.xs) - 1f,
    )
  }

  private fun assertWordsWhole(value: String) {
    val result = layoutOf(value)
    for (line in 0 until result.lineCount) {
      val end = result.getLineEnd(line, visibleEnd = true)
      assertTrue(
        "$value breaks inside a word at $end",
        end == value.length || value[end].isWhitespace(),
      )
    }
  }

  private fun px(dp: Dp): Float = with(compose.density) { dp.toPx() }

  private fun russian(): Boolean = Locale.getDefault().language == "ru"
}
