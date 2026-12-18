package com.nullnumber1.aifit.widget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp

internal const val WIDGET_PADDING_DP = 8f
internal const val CHIP_OVERHEAD_CHARS = 2
internal const val TITLE_FONT_SP = 16f
internal const val CHIP_FONT_SP = 13f
internal const val NARROW_CHIP_FONT_SP = 11f
internal const val DETAIL_FONT_SP = 12f
internal const val PROGRESS_FONT_SP = 14f
internal const val DETAIL_TAG = "widget-workout-detail"
internal const val DETAIL_TOP_PADDING_DP = 4f
internal const val CHIP_VERTICAL_PADDING_DP = 4f
internal const val NARROW_CHIP_VERTICAL_PADDING_DP = 2f
internal const val MIN_TITLE_LINES = 1

/** Below this width the widget uses the compact chip style. */
internal val wideChipWidth = 250.dp

/**
 * Measured size of one text style in dp at the current font scale.
 *
 * [charWidthDp] is the paint advance over the text divided by its length, [lineHeightDp] is one
 * line of the measured font, [fontPaddingDp] is the top and bottom padding a text view adds around
 * the lines once, and [fontSizeDp] is the size the platform resolved for the requested sp. All four
 * come from a real `TextView`/paint, so the Android 14+ non-linear curve is included: 16sp at
 * fontScale 2 resolves to 28dp, not the linear 32dp. Never recompute them as `sp * fontScale`.
 */
internal data class TextMetrics(
  val charWidthDp: Float,
  val lineHeightDp: Float,
  val fontPaddingDp: Float,
  val fontSizeDp: Float,
) {
  init {
    require(charWidthDp > 0f) { "charWidthDp must be positive" }
    require(lineHeightDp > 0f) { "lineHeightDp must be positive" }
    require(fontPaddingDp >= 0f) { "fontPaddingDp must not be negative" }
    require(fontSizeDp > 0f) { "fontSizeDp must be positive" }
  }
}

/** Measured metrics of every text style the widget draws. */
internal data class WidgetMetrics(
  val title: TextMetrics,
  val chip: TextMetrics,
  val detail: TextMetrics,
  val progress: TextMetrics,
)

/** What the widget draws after the height budget has dropped everything that does not fit. */
internal data class NextWorkoutLayout(
  val title: String,
  val titleLines: Int,
  val showChips: Boolean,
  val details: List<String>,
  val showProgress: Boolean,
  val freeHeightDp: Float,
)

/**
 * One wrapped title line. [visualLines] is how many lines the platform draws it in: one for a
 * normal line, more when a single word is wider than the widget and has to be broken anyway.
 */
internal data class TitleLine(val text: String, val visualLines: Int = 1) {
  init {
    require(visualLines >= 1) { "visualLines must be at least one" }
  }
}

internal fun contentWidth(size: DpSize): Float =
  (size.width.value - 2 * WIDGET_PADDING_DP).coerceAtLeast(1f)

internal fun contentHeight(size: DpSize): Float =
  (size.height.value - 2 * WIDGET_PADDING_DP).coerceAtLeast(0f)

/** Characters of a text that fit on one line at [charWidthDp] per character. */
internal fun charsPerLine(textWidthDp: Float, charWidthDp: Float): Int =
  (textWidthDp / charWidthDp).toInt().coerceAtLeast(1)

/**
 * Whole title lines that fit in [size] after the title font padding, [chipRowHeight], the
 * [inProgressLineHeight] line and [detailTopPadding]. The title always keeps at least
 * [MIN_TITLE_LINES] line.
 */
internal fun titleLineBudget(
  size: DpSize,
  titleMetrics: TextMetrics,
  chipRowHeight: Float,
  inProgressLineHeight: Float,
  detailTopPadding: Float,
): Int {
  val available =
    contentHeight(size) -
      titleMetrics.fontPaddingDp -
      chipRowHeight -
      inProgressLineHeight -
      detailTopPadding
  return (available / titleMetrics.lineHeightDp).toInt().coerceAtLeast(MIN_TITLE_LINES)
}

/**
 * Whole detail lines left below [titleLines] title lines, the chip row and the in-progress line.
 * Callers pass the actual wrapped title line count, so a short title gives its spare height back.
 */
internal fun detailLineBudget(
  size: DpSize,
  metrics: WidgetMetrics,
  titleLines: Int,
  chipRowHeight: Float,
  inProgress: Boolean,
  detailTopPadding: Float,
): Int {
  val progressHeight =
    if (inProgress) metrics.progress.lineHeightDp + metrics.progress.fontPaddingDp else 0f
  val available =
    contentHeight(size) -
      titleLines * metrics.title.lineHeightDp -
      metrics.title.fontPaddingDp -
      chipRowHeight -
      progressHeight -
      detailTopPadding
  return (available / metrics.detail.lineHeightDp).toInt().coerceAtLeast(0)
}

/**
 * Allocates the cell height in the documented drop order: details first, then the chip row, then
 * title lines. The title is budgeted before anything else, so it never stops at a word prefix while
 * a free line remains. A whole title returns its spare height to the chips and details.
 */
internal fun layoutNextWorkout(
  size: DpSize,
  metrics: WidgetMetrics,
  wrappedTitleLines: List<TitleLine>,
  details: List<String>,
  hasChips: Boolean,
  inProgress: Boolean,
  chipRowHeight: Float,
  detailTopPadding: Float,
): NextWorkoutLayout {
  val progressHeight =
    if (inProgress) metrics.progress.lineHeightDp + metrics.progress.fontPaddingDp else 0f
  val maxTitleLines =
    titleLineBudget(
      size = size,
      titleMetrics = metrics.title,
      chipRowHeight = 0f,
      inProgressLineHeight = progressHeight,
      detailTopPadding = 0f,
    )
  val titleBudget = budgetTitle(wrappedTitleLines, maxTitleLines)
  val titleLines = titleBudget.lines
  val title = titleBudget.text
  var remaining =
    contentHeight(size) -
      titleLines * metrics.title.lineHeightDp -
      metrics.title.fontPaddingDp -
      progressHeight

  var showChips = false
  if (hasChips && remaining >= chipRowHeight) {
    showChips = true
    remaining -= chipRowHeight
  }

  // Details are dropped before the chip row, so a dropped chip row also means no details.
  val detailBudget =
    if (hasChips && !showChips) {
      0
    } else {
      detailLineBudget(
        size = size,
        metrics = metrics,
        titleLines = titleLines,
        chipRowHeight = if (showChips) chipRowHeight else 0f,
        inProgress = inProgress,
        detailTopPadding = detailTopPadding,
      )
    }
  val shownDetails =
    fitDetails(details, detailBudget, charsPerLine(contentWidth(size), metrics.detail.charWidthDp))
  if (shownDetails.isNotEmpty()) {
    remaining -=
      detailTopPadding +
        shownDetails.size * metrics.detail.lineHeightDp +
        metrics.detail.fontPaddingDp
  }

  return NextWorkoutLayout(
    title = title,
    titleLines = titleLines,
    showChips = showChips,
    details = shownDetails,
    showProgress = inProgress,
    freeHeightDp = remaining.coerceAtLeast(0f),
  )
}

/** Title text and the number of lines it will occupy after the height budget. */
private data class TitleBudget(val text: String, val lines: Int)

/**
 * Takes whole wrapped lines while their visual line count fits [maxTitleLines]. The first line is
 * always kept, and a cut title loses a trailing separator or lone conjunction.
 */
private fun budgetTitle(wrappedTitleLines: List<TitleLine>, maxTitleLines: Int): TitleBudget {
  var shownLogicalLines = 0
  var lines = 0
  while (shownLogicalLines < wrappedTitleLines.size) {
    val next = wrappedTitleLines[shownLogicalLines].visualLines
    if (lines + next > maxTitleLines) break
    shownLogicalLines++
    lines += next
  }
  if (shownLogicalLines == 0) {
    // The title always keeps one line, even when that single word is wider than the cell.
    shownLogicalLines = 1
    lines = wrappedTitleLines.firstOrNull()?.visualLines ?: MIN_TITLE_LINES
  }
  val text =
    if (shownLogicalLines >= wrappedTitleLines.size) {
      wrappedTitleLines.joinToString(" ") { it.text }
    } else {
      trimDanglingTitle(wrappedTitleLines.take(shownLogicalLines).joinToString(" ") { it.text })
    }
  return TitleBudget(text = text, lines = lines)
}

/** Height of the one-line chip row: its text line, font padding and the vertical chip padding. */
internal fun chipRowHeight(metrics: WidgetMetrics, narrow: Boolean): Float =
  metrics.chip.lineHeightDp +
    metrics.chip.fontPaddingDp +
    (if (narrow) NARROW_CHIP_VERTICAL_PADDING_DP else CHIP_VERTICAL_PADDING_DP)

private val danglingPunctuation = setOf(',', ':', ';', '-', Char(0x2013))
private val danglingConjunctions = setOf("и", "and")

/**
 * Removes a trailing separator or a lone conjunction from a title cut at a word boundary, so the
 * last visible word does not look like the sentence continues: "Press, Pull and" becomes "Press,
 * Pull", then "Press". Never returns an empty string for non-empty input.
 */
internal fun trimDanglingTitle(text: String): String {
  var result = text.trimEnd()
  while (result.isNotEmpty()) {
    val withoutPunctuation = result.trimEnd { it in danglingPunctuation }.trimEnd()
    val lastWord = withoutPunctuation.substringAfterLast(' ')
    val hasEarlierWords = withoutPunctuation.contains(' ')
    if (lastWord.lowercase() in danglingConjunctions && hasEarlierWords) {
      result = withoutPunctuation.substringBeforeLast(' ').trimEnd()
    } else {
      return withoutPunctuation.ifEmpty { result }
    }
  }
  return result
}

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

/** Number of whole lines [text] needs when wrapped at [charsPerLine] characters. */
internal fun detailLineCount(text: String, charsPerLine: Int): Int =
  wrapIntoLines(text, charsPerLine, Int.MAX_VALUE).size

private fun wrapIntoLines(text: String, charsPerLine: Int, maxLines: Int): List<String> {
  if (charsPerLine <= 0 || maxLines <= 0) return emptyList()
  val words = text.split(' ').filter { it.isNotEmpty() }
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
