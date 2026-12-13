package com.nullnumber1.aifit.core.ui.label

import java.text.NumberFormat
import java.util.Locale

/**
 * A dose number in [locale] with at most one fraction digit and no trailing zero: 60.0 -> "60" and
 * 62.5 -> "62.5" in English or "62,5" in Russian. Grouping stays off so a value keeps its compact
 * form in a narrow log column.
 */
fun formatNumber(value: Double, locale: Locale = Locale.getDefault()): String =
  NumberFormat.getNumberInstance(locale)
    .apply {
      isGroupingUsed = false
      maximumFractionDigits = 1
    }
    .format(value)
