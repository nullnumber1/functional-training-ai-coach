package com.nullnumber1.aifit.features.catalog

import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Patterns are chosen by locale, not by a hard-coded day/month order. Kept in plain Kotlin so the
 * ViewModel stays testable in JVM-only unit tests without Android framework calls.
 */
internal fun shortDateFormatter(): DateTimeFormatter {
  val locale = Locale.getDefault()
  return DateTimeFormatter.ofPattern(if (locale.language == "ru") "d MMM" else "MMM d", locale)
}
