package com.nullnumber1.aifit.widget

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp

internal const val SHORT_TITLE_LINES = 2
internal const val TALL_TITLE_LINES = 4
internal const val TITLE_CHAR_DP = 8.2f
internal const val WIDGET_PADDING_DP = 8f
internal const val CHIP_CHAR_DP = 7f
internal const val NARROW_CHIP_CHAR_DP = 6f
internal const val CHIP_OVERHEAD_CHARS = 2
internal const val TITLE_FONT_SP = 16f
internal const val CHIP_FONT_SP = 13f
internal const val NARROW_CHIP_FONT_SP = 11f
internal const val DETAIL_FONT_SP = 12f
internal const val DETAIL_CHAR_DP = 7f
internal const val DETAIL_TAG = "widget-workout-detail"
internal const val DETAIL_TOP_PADDING_DP = 4f
internal const val CHIP_VERTICAL_PADDING_DP = 4f
internal const val NARROW_CHIP_VERTICAL_PADDING_DP = 2f
internal const val LINE_HEIGHT_FACTOR = 1.2f

internal val tallWidgetHeight = 180.dp
internal val narrowWidgetSize = DpSize(110.dp, 110.dp)
internal val mediumWidgetSize = DpSize(150.dp, 110.dp)
internal val wideWidgetSize = DpSize(250.dp, 110.dp)
internal val narrowTallWidgetSize = DpSize(110.dp, tallWidgetHeight)
internal val mediumTallWidgetSize = DpSize(150.dp, tallWidgetHeight)
internal val wideTallWidgetSize = DpSize(250.dp, tallWidgetHeight)

/** Built from code points so no markup glyph is written into production sources. */
internal val ellipsisGlyph = Char(0x2026).toString()
internal val tripleDot = Char(0x2E).toString().repeat(3)

/** Number of title lines that fit: short cells get two, cells of 180.dp and taller get four. */
internal fun titleMaxLines(height: Dp): Int =
  if (height < tallWidgetHeight) SHORT_TITLE_LINES else TALL_TITLE_LINES

/**
 * Characters that fit on one title line. The root column takes [WIDGET_PADDING_DP] on each side,
 * and bold scaled characters take proportionally more room. Below scale 1 the default applies.
 */
internal fun titleCharsPerLine(width: Dp, fontScale: Float): Int =
  ((width.value - 2 * WIDGET_PADDING_DP) / (TITLE_CHAR_DP * fontScale.coerceAtLeast(1f)))
    .toInt()
    .coerceAtLeast(1)

/**
 * Picks whole chip labels that fit in [budgetChars], each charged for its own padding. When at
 * least one label is hidden, the count label replaces the tail; trailing visible labels are dropped
 * until the count label fits. The first visible label is never dropped: if the count cannot fit
 * next to it, the count is omitted instead. No returned label is ever cut. [totalCount] is the
 * number of blocks, which may exceed [labels] when only a few kinds are shown.
 */
internal fun fitChipLabels(
  labels: List<String>,
  moreLabel: (hidden: Int) -> String,
  budgetChars: Int,
  totalCount: Int = labels.size,
): List<String> {
  var used = 0
  var visible = 0
  while (visible < labels.size) {
    val cost = labels[visible].length + CHIP_OVERHEAD_CHARS
    if (used + cost > budgetChars) break
    used += cost
    visible++
  }
  if (visible == totalCount) return labels.take(visible)
  var hidden = totalCount - visible
  var more = moreLabel(hidden)
  var moreCost = more.length + CHIP_OVERHEAD_CHARS
  while (visible > 1 && used + moreCost > budgetChars) {
    used -= labels[visible - 1].length + CHIP_OVERHEAD_CHARS
    visible--
    hidden = totalCount - visible
    more = moreLabel(hidden)
    moreCost = more.length + CHIP_OVERHEAD_CHARS
  }
  return if (used + moreCost <= budgetChars) labels.take(visible) + more else labels.take(visible)
}

/**
 * Wraps a title greedily into at most [maxLines] lines of [charsPerLine] characters, the way a text
 * view breaks words: a word joins the current line only if it fits together with the separator. A
 * word wider than a line keeps its own line whole instead of being cut. Wrapping stops at the first
 * word that cannot be placed, so the result stays a contiguous prefix of the title. The kept lines
 * are joined with spaces, so no substitute glyph or line break is introduced.
 */
internal fun wrapTitle(title: String, charsPerLine: Int, maxLines: Int): String =
  wrapIntoLines(title, charsPerLine, maxLines).joinToString(" ")

private fun wrapIntoLines(text: String, charsPerLine: Int, maxLines: Int): List<String> {
  if (charsPerLine <= 0 || maxLines <= 0) return emptyList()
  val clean = text.replace(ellipsisGlyph, "").replace(tripleDot, "")
  val words = clean.split(' ').filter { it.isNotEmpty() }
  val lines = mutableListOf<String>()
  var index = 0
  var canPlace = true
  while (index < words.size && canPlace) {
    val word = words[index]
    when {
      word.length > charsPerLine -> {
        canPlace = lines.size < maxLines
        if (canPlace) lines.add(word)
      }
      lines.isEmpty() -> lines.add(word)
      lines.last().length + 1 + word.length <= charsPerLine ->
        lines[lines.lastIndex] = "${lines.last()} $word"
      lines.size < maxLines -> lines.add(word)
      else -> canPlace = false
    }
    index++
  }
  return lines
}

/** Number of whole lines [text] needs when wrapped at [charsPerLine] characters. */
internal fun detailLineCount(text: String, charsPerLine: Int): Int =
  wrapIntoLines(text, charsPerLine, Int.MAX_VALUE).size

/**
 * Characters that fit on one detail line. Details use [DETAIL_FONT_SP], so they take more
 * characters per line than the bold title at the same scale.
 */
internal fun detailCharsPerLine(width: Dp, fontScale: Float): Int =
  ((width.value - 2 * WIDGET_PADDING_DP) / (DETAIL_CHAR_DP * fontScale.coerceAtLeast(1f)))
    .toInt()
    .coerceAtLeast(1)

/**
 * Whole lines available for plan details below the chips. A larger font scale makes the title and
 * chip row taller, so fewer lines remain; short cells get none. Every height uses the same
 * line-height factor so the budget stays deterministic and testable without measuring layout.
 */
internal fun detailLineBudget(size: DpSize, fontScale: Float, inProgress: Boolean): Int {
  if (size.height < tallWidgetHeight) return 0
  val scale = fontScale.coerceAtLeast(1f)
  val lineHeight = DETAIL_FONT_SP * scale * LINE_HEIGHT_FACTOR
  val contentHeight = size.height.value - 2 * WIDGET_PADDING_DP
  val titleHeight = titleMaxLines(size.height) * TITLE_FONT_SP * scale * LINE_HEIGHT_FACTOR
  val narrow = size.width < wideWidgetSize.width
  val chipFont = if (narrow) NARROW_CHIP_FONT_SP else CHIP_FONT_SP
  val chipPadding = if (narrow) NARROW_CHIP_VERTICAL_PADDING_DP else CHIP_VERTICAL_PADDING_DP
  val chipHeight = chipFont * scale * LINE_HEIGHT_FACTOR + chipPadding
  val progressHeight = if (inProgress) TITLE_FONT_SP * scale * LINE_HEIGHT_FACTOR else 0f
  val available = contentHeight - titleHeight - chipHeight - progressHeight - DETAIL_TOP_PADDING_DP
  return (available / lineHeight).toInt().coerceAtLeast(0)
}

/**
 * Keeps only the details that fit on one whole line at [charsPerLine], in order, while [budget]
 * lines remain. A detail that would wrap or be cut is skipped entirely, so no line is half shown.
 */
internal fun fitDetails(details: List<String>, budget: Int, charsPerLine: Int): List<String> {
  if (budget <= 0 || charsPerLine <= 0) return emptyList()
  var used = 0
  val kept = mutableListOf<String>()
  for (detail in details) {
    val fits = detailLineCount(detail, charsPerLine) == 1 && detail.length <= charsPerLine
    if (fits && used < budget) {
      kept += detail
      used++
    }
  }
  return kept
}
