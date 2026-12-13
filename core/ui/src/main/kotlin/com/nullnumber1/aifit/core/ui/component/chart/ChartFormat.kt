package com.nullnumber1.aifit.core.ui.component.chart

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import com.nullnumber1.aifit.core.ui.label.formatNumber
import java.util.Locale
import kotlin.math.roundToInt

/** Decimal label of a Float: avoids printing the binary tail of a value like 62.3f. */
internal fun formatChartValue(value: Float, locale: Locale): String =
  formatNumber(value.toString().toDouble(), locale)

/** Default value formatter of a chart, bound to the configuration locale of the UI. */
@Composable
internal fun rememberChartValueLabel(): (Float) -> String {
  val locale = LocalConfiguration.current.locales[0]
  return remember(locale) { { value: Float -> formatChartValue(value, locale) } }
}

/**
 * Caption of a bar, passed through the chart's value formatter. Counts round to a whole number by
 * default; a chart with fractional data passes [transform] that keeps its precision.
 */
internal fun formatBarValue(
  value: Float,
  valueLabel: (Float) -> String,
  transform: (Float) -> Float = { it.roundToInt().toFloat() },
): String = valueLabel(transform(value))
