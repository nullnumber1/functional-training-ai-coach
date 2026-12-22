package com.nullnumber1.aifit.widget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp

internal const val WIDGET_PADDING_DP = 8f

/** Space between block chips; the value of `AppTheme.spacing.s`. */
internal const val CHIP_SPACING_DP = 8f
internal const val CHIP_OVERHEAD_CHARS = 2
internal const val TITLE_FONT_SP = 16f
internal const val CHIP_FONT_SP = 13f
internal const val NARROW_CHIP_FONT_SP = 11f
internal const val DETAIL_FONT_SP = 12f
internal const val PROGRESS_FONT_SP = 14f
internal const val ACTION_FONT_SP = 14f
internal const val STATUS_FONT_SP = 14f

/**
 * Cell size below which a workout has no button. A 2x2 cell of a phone is a little narrower than
 * 180 dp; from this width the longest label fits next to the icon at the default font size.
 */
internal const val ACTION_MIN_CELL_WIDTH_DP = 170f
internal const val ACTION_MIN_CELL_HEIGHT_DP = 200f
internal const val ACTION_LABEL_HEIGHT_DP = 52f
internal const val ACTION_ICON_ONLY_HEIGHT_DP = 48f

/** Space between the text and the button; the value of `AppTheme.spacing.s`. */
internal const val ACTION_GAP_DP = 8f

/** Width of a labelled Glance button without its text: 16 start, 18 icon, 8 space and 24 end. */
internal const val ACTION_LABEL_EXTRA_WIDTH_DP = 66f

/** From this resolved font size the action keeps only its icon and moves the label to TalkBack. */
internal const val ACTION_LABEL_MAX_FONT_DP = 16f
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

/**
 * Measured metrics of every text style the widget draws. [actionLabelWidthDp] is the width of the
 * longest button label, so every state of the widget has the same form of the button in one cell.
 */
internal data class WidgetMetrics(
  val title: TextMetrics,
  val chip: TextMetrics,
  val detail: TextMetrics,
  val progress: TextMetrics,
  val action: TextMetrics = progress,
  val actionLabelWidthDp: Float = 0f,
)

/** What the widget draws after the height budget has dropped everything that does not fit. */
internal data class NextWorkoutLayout(
  val title: String,
  val titleLines: Int,
  val showChips: Boolean,
  val details: List<String>,
  val showProgress: Boolean,
  val freeHeightDp: Float,
  val showAction: Boolean = false,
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
  actionHeight: Float = 0f,
): Int {
  val available =
    contentHeight(size) -
      titleMetrics.fontPaddingDp -
      chipRowHeight -
      inProgressLineHeight -
      detailTopPadding -
      actionHeight
  return (available / titleMetrics.lineHeightDp).toInt().coerceAtLeast(MIN_TITLE_LINES)
}

/** Height of one detail line. Every detail is its own text view, so each pays its font padding. */
internal fun detailLineHeight(metrics: WidgetMetrics): Float =
  metrics.detail.lineHeightDp + metrics.detail.fontPaddingDp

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
  actionHeight: Float = 0f,
): Int {
  val progressHeight =
    if (inProgress) metrics.progress.lineHeightDp + metrics.progress.fontPaddingDp else 0f
  val available =
    contentHeight(size) -
      titleLines * metrics.title.lineHeightDp -
      metrics.title.fontPaddingDp -
      chipRowHeight -
      progressHeight -
      detailTopPadding -
      actionHeight
  return (available / detailLineHeight(metrics)).toInt().coerceAtLeast(0)
}

/**
 * Allocates the cell height in the documented drop order: details first, then the chip row, then
 * title lines. The title is budgeted before anything else, so it never stops at a word prefix while
 * a free line remains. A whole title returns its spare height to the chips, details and action; the
 * action is drawn only from height that no chip or detail needs. [actionHeight] includes the gap
 * above the button.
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
  actionHeight: Float = 0f,
  detailWidthDp: (String) -> Float = { it.length * metrics.detail.charWidthDp },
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

  // The action only takes spare height: it appears when it costs neither a chip nor a detail, so
  // the workout summary is never pushed out to make room for it.
  val action =
    chooseAction(
      size = size,
      metrics = metrics,
      titleLines = titleLines,
      details = details,
      hasChips = hasChips,
      inProgress = inProgress,
      chipRowHeight = chipRowHeight,
      detailTopPadding = detailTopPadding,
      actionHeight = actionHeight,
      remaining = remaining,
      detailWidthDp = detailWidthDp,
    )
  if (action.show) remaining -= actionHeight
  if (action.showChips) remaining -= chipRowHeight
  if (action.details.isNotEmpty()) {
    remaining -= detailTopPadding + action.details.size * detailLineHeight(metrics)
  }

  return NextWorkoutLayout(
    title = title,
    titleLines = titleLines,
    showChips = action.showChips,
    details = action.details,
    showProgress = inProgress,
    freeHeightDp = remaining.coerceAtLeast(0f),
    showAction = action.show,
  )
}

/** The action decision: whether it fits, and the chip row and details that then remain. */
private data class ActionChoice(
  val show: Boolean,
  val showChips: Boolean,
  val details: List<String>,
)

/**
 * Shows the action only when it fits in the spare height without reducing the chip row or the
 * detail lines that would be drawn without it. A full cell therefore keeps its summary, and a cell
 * with room gains the primary action at the bottom.
 */
private fun chooseAction(
  size: DpSize,
  metrics: WidgetMetrics,
  titleLines: Int,
  details: List<String>,
  hasChips: Boolean,
  inProgress: Boolean,
  chipRowHeight: Float,
  detailTopPadding: Float,
  actionHeight: Float,
  remaining: Float,
  detailWidthDp: (String) -> Float,
): ActionChoice {
  fun detailsAt(chipRow: Float, action: Float): List<String> =
    fitDetails(
      details,
      detailLineBudget(
        size = size,
        metrics = metrics,
        titleLines = titleLines,
        chipRowHeight = chipRow,
        inProgress = inProgress,
        detailTopPadding = detailTopPadding,
        actionHeight = action,
      ),
      contentWidth(size),
      detailWidthDp,
    )

  val chipsWithoutAction = hasChips && remaining >= chipRowHeight
  val detailsWithoutAction =
    detailsAt(chipRow = if (chipsWithoutAction) chipRowHeight else 0f, action = 0f)
  val remainingAfterAction = remaining - actionHeight
  val chipsWithAction = hasChips && remainingAfterAction >= chipRowHeight
  val detailsWithAction =
    detailsAt(chipRow = if (chipsWithAction) chipRowHeight else 0f, action = actionHeight)
  val show =
    actionHeight > 0f &&
      remaining >= actionHeight &&
      chipsWithAction == chipsWithoutAction &&
      detailsWithAction.size == detailsWithoutAction.size
  return if (show) {
    ActionChoice(show = true, showChips = chipsWithAction, details = detailsWithAction)
  } else {
    ActionChoice(show = false, showChips = chipsWithoutAction, details = detailsWithoutAction)
  }
}

/** Title text and the number of lines it will occupy after the height budget. */
private data class TitleBudget(val text: String, val lines: Int)

/**
 * Takes whole wrapped lines while their visual line count fits [maxTitleLines]. The first line is
 * always kept (capped at [maxTitleLines] visual lines), and a cut title loses a trailing separator
 * or lone conjunction.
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
    // The title always keeps its first word, even when it is wider than the cell, but never takes
    // more lines than the cell has: the text view clips the word instead of the parent clipping it.
    shownLogicalLines = 1
    lines =
      (wrappedTitleLines.firstOrNull()?.visualLines ?: MIN_TITLE_LINES)
        .coerceAtMost(maxTitleLines)
        .coerceAtLeast(MIN_TITLE_LINES)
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
 * Picks whole chip labels that fit in [budgetChars], each charged for its own padding and, after
 * the first, for the [gapChars] between chips. When at least one label is hidden, the count label
 * replaces the tail; trailing visible labels are dropped until the count label fits. The first
 * visible label is never dropped: if the count cannot fit next to it, the count is omitted instead.
 * No returned label is ever cut. [totalCount] is the number of blocks, which may exceed [labels]
 * when only a few kinds are shown.
 */
internal fun fitChipLabels(
  labels: List<String>,
  moreLabel: (hidden: Int) -> String,
  budgetChars: Int,
  totalCount: Int = labels.size,
  gapChars: Int = 0,
): List<String> {
  fun costAt(index: Int, text: String): Int =
    text.length + CHIP_OVERHEAD_CHARS + if (index > 0) gapChars else 0

  var used = 0
  var visible = 0
  while (visible < labels.size) {
    val cost = costAt(visible, labels[visible])
    if (used + cost > budgetChars) break
    used += cost
    visible++
  }
  if (visible == totalCount) return labels.take(visible)
  var hidden = totalCount - visible
  var more = moreLabel(hidden)
  var moreCost = costAt(visible, more)
  while (visible > 1 && used + moreCost > budgetChars) {
    visible--
    used -= costAt(visible, labels[visible])
    hidden = totalCount - visible
    more = moreLabel(hidden)
    moreCost = costAt(visible, more)
  }
  return if (used + moreCost <= budgetChars) labels.take(visible) + more else labels.take(visible)
}

/**
 * Keeps only the details whose measured [widthOf] fits one line of [maxWidthDp], in order, while
 * [budget] lines remain. A detail that would wrap or be ellipsized is skipped entirely, so no line
 * is half shown.
 */
internal fun fitDetails(
  details: List<String>,
  budget: Int,
  maxWidthDp: Float,
  widthOf: (String) -> Float,
): List<String> {
  if (budget <= 0) return emptyList()
  return details.filter { widthOf(it) <= maxWidthDp }.take(budget)
}
