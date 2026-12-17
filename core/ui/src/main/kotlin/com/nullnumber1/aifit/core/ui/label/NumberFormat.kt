package com.nullnumber1.aifit.core.ui.label

import java.math.BigDecimal
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.util.Locale

/**
 * A dose number in [locale] with at most one fraction digit and no trailing zero: 60.0 -> "60" and
 * 62.5 -> "62.5" in English or "62,5" in Russian. Grouping stays off so a value keeps its compact
 * form in a narrow log column. Composable callers pass the configuration locale: the process
 * default does not follow the app language selected through LocaleManager. A signed zero prints as
 * "0": DecimalFormat would otherwise add a negative prefix to a negative zero.
 */
fun formatNumber(value: Double, locale: Locale): String {
  val normalized = if (value == 0.0) 0.0 else value
  return NumberFormat.getNumberInstance(locale)
    .apply {
      isGroupingUsed = false
      maximumFractionDigits = 1
    }
    .format(normalized)
}

/**
 * Full-precision number for an editable field: no rounding or grouping, only the locale decimal
 * separator. Unlike [formatNumber], this keeps a value such as 1.23 km intact for the parser, so
 * saving an edited draft does not change the stored distance.
 */
fun formatEditableNumber(value: Double, locale: Locale): String {
  val plain = BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
  val separator = DecimalFormatSymbols.getInstance(locale).decimalSeparator
  return if (separator == '.') plain else plain.replace('.', separator)
}
