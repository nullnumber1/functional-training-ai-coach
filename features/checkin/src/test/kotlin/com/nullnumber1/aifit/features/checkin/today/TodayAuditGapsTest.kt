package com.nullnumber1.aifit.features.checkin.today

import android.content.Context
import android.provider.Settings
import androidx.compose.material3.Surface
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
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

  // Item 1: the dose chip keeps the block name whole at every scale and width.
  @Test fun `item 1 English normal font block chip clears the name`() = checkBlockChip(false)

  @Test
  @Config(fontScale = 2f)
  fun `item 1 English double font block name stays whole`() = checkBlockChip(null)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `item 1 Russian normal font block chip clears the name`() = checkBlockChip(false)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 1 Russian double font block chip drops below the name`() = checkBlockChip(true)

  @Test
  @Config(qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `item 1 narrow screen block chip drops below the name`() = checkBlockChip(true)

  @Test
  @Config(qualifiers = "en-w360dp-h800dp-xxhdpi", fontScale = 1.5f)
  fun `item 1 English intermediate font block name stays whole`() = checkBlockChip(null)

  @Test
  @Config(qualifiers = "en-w360dp-h800dp-xxhdpi", fontScale = 1.75f)
  fun `item 1 English high intermediate font block name stays whole`() = checkBlockChip(null)

  @Test
  @Config(qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 1.5f)
  fun `item 1 Russian intermediate font block name stays whole`() = checkBlockChip(null)

  @Test
  @Config(qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 1.75f)
  fun `item 1 Russian high intermediate font block name stays whole`() = checkBlockChip(null)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1.75f)
  fun `item 1 Russian wide intermediate font block name stays whole`() = checkBlockChip(null)

  private fun checkBlockChip(chipBelow: Boolean?) {
    renderReady()
    val name = label(BlockKind.Warmup.labelRes())
    val chip =
      context.getString(
        CoreR.string.value_with_unit,
        "3",
        context.resources.getQuantityString(CoreR.plurals.stat_unit_exercises, 3, 3),
      )
    // At double font size the block row can sit below the fold; bring it into view first.
    compose.onNodeWithContentDescription(chip, useUnmergedTree = true).performScrollTo()
    val title = text(name)
    val dose = textByDescription(chip)
    val screen = compose.onRoot().fetchSemanticsNode().size.width.toFloat()
    assertTrue(
      "dose chip is off screen: ${dose.boundsInRoot}",
      dose.boundsInRoot.right <= screen + 1f,
    )
    if (chipBelow == true) {
      assertTrue(
        "chip stayed beside the block name: ${title.boundsInRoot}, ${dose.boundsInRoot}",
        dose.boundsInRoot.top >= title.boundsInRoot.bottom - 1f,
      )
    } else if (chipBelow == false) {
      assertTrue(
        "chip moved below the block name: ${title.boundsInRoot}, ${dose.boundsInRoot}",
        dose.boundsInRoot.left >= title.boundsInRoot.right - 1f,
      )
    }
    assertGap(title.boundsInRoot, dose.boundsInRoot, "block name and dose chip")
    assertWordsWhole(name)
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

  private fun label(resId: Int): String = context.getString(resId)

  private fun quantity(id: Int, count: Int): String =
    context.resources.getQuantityString(id, count, count)

  private fun text(value: String): SemanticsNode {
    val nodes = compose.onAllNodesWithText(value, useUnmergedTree = true).fetchSemanticsNodes()
    val node = nodes.maxByOrNull { it.boundsInRoot.height }!!
    assertTrue(
      "text '$value' is outside the viewport: ${nodes.map { it.boundsInRoot }}",
      node.boundsInRoot.height > 0f,
    )
    return node
  }

  private fun textByDescription(value: String): SemanticsNode {
    val node =
      compose.onNodeWithContentDescription(value, useUnmergedTree = true).fetchSemanticsNode()
    assertTrue("chip '$value' is outside the viewport", node.boundsInRoot.height > 0f)
    return node
  }

  private fun layoutOf(value: String): TextLayoutResult {
    val node = compose.onAllNodesWithText(value, useUnmergedTree = true)[0].fetchSemanticsNode()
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
