package com.nullnumber1.aifit.core.ui.component.chart

import com.nullnumber1.aifit.core.ui.label.formatNumber
import kotlin.math.roundToInt

/** Decimal label of a Float: avoids printing the binary tail of a value like 62.3f. */
internal fun formatChartValue(value: Float): String = formatNumber(value.toString().toDouble())

/** Whole-number caption of a bar, passed through the chart's value formatter. */
internal fun formatBarValue(value: Float, valueLabel: (Float) -> String): String =
  valueLabel(value.roundToInt().toFloat())
