package com.nullnumber1.aifit.widget

import androidx.compose.ui.unit.DpSize
import kotlin.math.ceil

/**
 * True when the button keeps its text in [size]: the resolved font is not too large and a label of
 * [labelWidthDp] fits on one line next to the icon. Otherwise only the icon and the TalkBack label
 * stay.
 */
internal fun fitsActionLabel(size: DpSize, fontSizeDp: Float, labelWidthDp: Float): Boolean =
  fontSizeDp <= ACTION_LABEL_MAX_FONT_DP &&
    labelWidthDp + ACTION_LABEL_EXTRA_WIDTH_DP <= contentWidth(size)

internal fun showActionLabel(size: DpSize, metrics: WidgetMetrics): Boolean =
  fitsActionLabel(size, metrics.action.fontSizeDp, metrics.actionLabelWidthDp)

/** Height of the button itself, with or without its text. */
internal fun actionButtonHeight(showLabel: Boolean): Float =
  if (showLabel) ACTION_LABEL_HEIGHT_DP else ACTION_ICON_ONLY_HEIGHT_DP

/**
 * Height of Generate when [roomDp] is left for the status text and the button. A labelled button
 * gives up its extra height when that keeps a text of [statusHeightDp] on the widget.
 */
internal fun generateButtonHeight(
  showLabel: Boolean,
  statusHeightDp: Float,
  roomDp: Float,
): Float {
  val full = actionButtonHeight(showLabel)
  val fitsOnlyBelowLowButton =
    statusHeightDp + full > roomDp && statusHeightDp + ACTION_ICON_ONLY_HEIGHT_DP <= roomDp
  return if (fitsOnlyBelowLowButton) ACTION_ICON_ONLY_HEIGHT_DP else full
}

/** True when a cell is large enough to carry the button of a workout. */
internal fun hasActionSize(size: DpSize): Boolean =
  size.width.value >= ACTION_MIN_CELL_WIDTH_DP && size.height.value >= ACTION_MIN_CELL_HEIGHT_DP

/**
 * Height that the button and the gap above it need in [size], or zero when the cell is too small to
 * carry a button.
 */
internal fun actionHeightFor(size: DpSize, metrics: WidgetMetrics): Float =
  if (hasActionSize(size)) {
    ACTION_GAP_DP + actionButtonHeight(showActionLabel(size, metrics))
  } else {
    0f
  }

/** Whole characters taken by the gap between two chips at [charWidthDp] per character. */
internal fun chipGapChars(spacingDp: Float, charWidthDp: Float): Int =
  ceil(spacingDp / charWidthDp).toInt().coerceAtLeast(0)
