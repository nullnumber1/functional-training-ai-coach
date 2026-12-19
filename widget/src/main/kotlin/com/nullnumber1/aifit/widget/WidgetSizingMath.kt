package com.nullnumber1.aifit.widget

import androidx.compose.ui.unit.DpSize
import kotlin.math.ceil

/**
 * True when the action keeps its text; at large font sizes only the icon and TalkBack label stay.
 */
internal fun showActionLabel(metrics: WidgetMetrics): Boolean =
  metrics.action.fontSizeDp <= ACTION_LABEL_MAX_FONT_DP

/** Height the action button needs in [size], or zero when the cell is too small to carry one. */
internal fun actionHeightFor(size: DpSize, metrics: WidgetMetrics): Float =
  if (
    size.width.value >= ACTION_MIN_CELL_WIDTH_DP && size.height.value >= ACTION_MIN_CELL_HEIGHT_DP
  ) {
    if (showActionLabel(metrics)) ACTION_LABEL_HEIGHT_DP else ACTION_ICON_ONLY_HEIGHT_DP
  } else {
    0f
  }

/** Whole characters taken by the gap between two chips at [charWidthDp] per character. */
internal fun chipGapChars(spacingDp: Float, charWidthDp: Float): Int =
  ceil(spacingDp / charWidthDp).toInt().coerceAtLeast(0)
