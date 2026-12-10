package com.nullnumber1.aifit.features.history

import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Patterns are chosen by locale, not by a hard-coded day/month order. Kept in plain Kotlin so the
 * mapping layer stays testable in JVM-only unit tests without Android framework calls.
 */
internal fun shortDateFormatter(): DateTimeFormatter = dateFormatter("MMM d", "d MMM")

internal fun fullDateFormatter(): DateTimeFormatter =
  dateFormatter("MMM d, yyyy", "d MMM yyyy 'г.'")

private fun dateFormatter(english: String, russian: String): DateTimeFormatter {
  val locale = Locale.getDefault()
  return DateTimeFormatter.ofPattern(if (locale.language == "ru") russian else english, locale)
}
