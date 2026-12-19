package com.nullnumber1.aifit.widget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Chip rows charge the visible gap between chips and the action keeps its share of the cell. */
class WidgetLayoutMathChipSpacingTest {
  private val metrics =
    WidgetMetrics(
      title =
        TextMetrics(charWidthDp = 14f, lineHeightDp = 30f, fontPaddingDp = 0f, fontSizeDp = 28f),
      chip =
        TextMetrics(charWidthDp = 7f, lineHeightDp = 18f, fontPaddingDp = 0f, fontSizeDp = 16f),
      detail =
        TextMetrics(charWidthDp = 9f, lineHeightDp = 20f, fontPaddingDp = 0f, fontSizeDp = 18f),
      progress =
        TextMetrics(charWidthDp = 11f, lineHeightDp = 22f, fontPaddingDp = 0f, fontSizeDp = 20f),
      action =
        TextMetrics(charWidthDp = 8f, lineHeightDp = 18f, fontPaddingDp = 2f, fontSizeDp = 14f),
    )
  private val twoByTwo = DpSize(180.dp, 217.dp)
  private val fourByTwo = DpSize(360.dp, 217.dp)

  @Test
  fun `chip gap is at least the design spacing token`() {
    assertTrue(CHIP_SPACING_DP >= 8f, "chip gap: $CHIP_SPACING_DP")
  }

  @Test
  fun `chip gap is charged between chips but not before the first`() {
    val labels = listOf("Warm-up", "Strength")
    val budget = 19

    assertEquals(labels, fitChipLabels(labels, { "$it more" }, budget))
    assertEquals(
      listOf("Warm-up", "1 more"),
      fitChipLabels(
        labels,
        { "$it more" },
        budget,
        gapChars = chipGapChars(CHIP_SPACING_DP, metrics.chip.charWidthDp),
      ),
    )
  }

  @Test
  fun `a tall cell keeps the action the chips and every detail`() {
    listOf(twoByTwo, fourByTwo).forEach { cell ->
      val layout =
        layoutNextWorkout(
          size = cell,
          metrics = metrics,
          wrappedTitleLines = listOf(TitleLine("Morning strength")),
          details = listOf("Planned 45 min", "8 exercises"),
          hasChips = true,
          inProgress = false,
          chipRowHeight = 20f,
          detailTopPadding = 4f,
          actionHeight = actionHeightFor(cell, metrics),
        )

      assertTrue(layout.showAction, "action missing in $cell")
      assertTrue(layout.showChips, "chips missing in $cell")
      assertEquals(listOf("Planned 45 min", "8 exercises"), layout.details)
      assertTrue(
        layout.freeHeightDp <= cell.height.value / 3f,
        "more than a third empty in $cell: ${layout.freeHeightDp}",
      )
    }
  }

  @Test
  fun `a small cell has no action`() {
    assertEquals(0f, actionHeightFor(DpSize(150.dp, 180.dp), metrics))
    assertEquals(0f, actionHeightFor(DpSize(110.dp, 217.dp), metrics))
  }

  @Test
  fun `a large font keeps the icon button instead of the label`() {
    val large = metrics.copy(action = metrics.action.copy(fontSizeDp = 28f))

    assertEquals(false, showActionLabel(large))
    assertEquals(48f, actionHeightFor(twoByTwo, large))
    assertEquals(true, showActionLabel(metrics))
    assertEquals(52f, actionHeightFor(twoByTwo, metrics))
  }
}
