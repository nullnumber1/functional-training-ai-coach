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
    assertEquals(0f, actionHeightFor(DpSize(169.5.dp, 217.dp), metrics))
  }

  @Test
  fun `a 2x2 cell that is not a whole number of dp has the action`() {
    val expected = actionHeightFor(twoByTwo, metrics)

    assertEquals(expected, actionHeightFor(DpSize(170.dp, 217.dp), metrics))
    assertEquals(expected, actionHeightFor(DpSize(179.5.dp, 216.8.dp), metrics))
  }

  @Test
  fun `a large font keeps the icon button instead of the label`() {
    val large = metrics.copy(action = metrics.action.copy(fontSizeDp = 28f))

    assertEquals(false, showActionLabel(twoByTwo, large))
    assertEquals(48f + ACTION_GAP_DP, actionHeightFor(twoByTwo, large))
    assertEquals(true, showActionLabel(twoByTwo, metrics))
    assertEquals(52f + ACTION_GAP_DP, actionHeightFor(twoByTwo, metrics))
  }

  @Test
  fun `a label wider than the button leaves only the icon`() {
    // 180 - 2 * 8 padding - 66 for the icon and the button padding leaves 98dp for the label.
    val fits = metrics.copy(actionLabelWidthDp = 98f)
    val tooWide = metrics.copy(actionLabelWidthDp = 99f)

    assertEquals(true, showActionLabel(twoByTwo, fits))
    assertEquals(false, showActionLabel(twoByTwo, tooWide))
    assertEquals(true, showActionLabel(fourByTwo, tooWide))
    assertEquals(48f + ACTION_GAP_DP, actionHeightFor(twoByTwo, tooWide))
  }

  @Test
  fun `Generate gives up its extra height only to keep the text`() {
    // 110 - 2 * 8 padding - 8 gap leaves 86dp for the text and the button.
    assertEquals(52f, generateButtonHeight(showLabel = true, statusHeightDp = 34f, roomDp = 86f))
    assertEquals(48f, generateButtonHeight(showLabel = true, statusHeightDp = 35f, roomDp = 86f))
    assertEquals(48f, generateButtonHeight(showLabel = true, statusHeightDp = 38f, roomDp = 86f))
    assertEquals(52f, generateButtonHeight(showLabel = true, statusHeightDp = 39f, roomDp = 86f))
    assertEquals(48f, generateButtonHeight(showLabel = false, statusHeightDp = 39f, roomDp = 86f))
  }

  @Test
  fun `the action gives way when only its gap does not fit`() {
    // 201 - 30 title - 20 chips - 44 details leaves 107dp, so a taller block than that is dropped.
    fun layout(actionHeight: Float) =
      layoutNextWorkout(
        size = twoByTwo,
        metrics = metrics,
        wrappedTitleLines = listOf(TitleLine("Row")),
        details = listOf("Planned 45 min", "8 exercises"),
        hasChips = true,
        inProgress = false,
        chipRowHeight = 20f,
        detailTopPadding = 4f,
        actionHeight = actionHeight,
      )

    assertTrue(layout(107f).showAction)
    val without = layout(107f + ACTION_GAP_DP)
    assertEquals(false, without.showAction)
    assertTrue(without.showChips)
    assertEquals(listOf("Planned 45 min", "8 exercises"), without.details)
  }
}
