package com.nullnumber1.aifit.core.ui.label

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Date and time captions for one explicit locale. The locale is a constructor argument: the process
 * default does not follow the app's language selection, so passing it keeps user-visible dates in
 * the language of the UI.
 */
class AppDateFormatter(private val locale: Locale) {

  private val russian = locale.language == "ru"
  private val shortFormat = formatter(if (russian) "d MMM" else "MMM d", locale)
  private val fullFormat = formatter(if (russian) "d MMM yyyy 'г.'" else "MMM d, yyyy", locale)
  private val monthFormat = formatter("LLLL yyyy", locale)

  /** "Nov 30" or "30 нояб." — the axis and row caption. */
  fun short(date: LocalDate): String = shortFormat.format(date)

  /** "Nov 30, 2026" or "30 нояб. 2026 г." — the full date in a screen header. */
  fun full(date: LocalDate): String = fullFormat.format(date)

  /** A stand-alone month in nominative case, capitalized as a section title. */
  fun monthYear(month: YearMonth): String =
    monthFormat.format(month).replaceFirstChar { it.uppercase(locale) }

  fun time(value: LocalDateTime): String = TIME_FORMAT.format(value)

  private companion object {
    val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

    fun formatter(pattern: String, locale: Locale): DateTimeFormatter =
      DateTimeFormatter.ofPattern(pattern, locale)
  }
}
