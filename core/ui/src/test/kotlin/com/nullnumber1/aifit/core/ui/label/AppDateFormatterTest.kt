package com.nullnumber1.aifit.core.ui.label

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

/** Date captions come from the formatter's locale, never from the process default. */
class AppDateFormatterTest {

  private val date = LocalDate.of(2026, 11, 30)
  private val dateTime = LocalDateTime.of(2026, 12, 12, 9, 12)
  private val month = YearMonth.of(2026, 11)

  @Test
  fun `English captions keep their original order and month names`() {
    val formatter = AppDateFormatter(Locale.ENGLISH)
    assertEquals("Nov 30", formatter.short(date))
    assertEquals("Nov 30, 2026", formatter.full(date))
    assertEquals("November 2026", formatter.monthYear(month))
    assertEquals("09:12", formatter.time(dateTime))
  }

  @Test
  fun `Russian captions use abbreviated months and nominative month headers`() {
    val formatter = AppDateFormatter(Locale.forLanguageTag("ru"))
    assertEquals("30 нояб.", formatter.short(date))
    assertEquals("30 нояб. 2026 г.", formatter.full(date))
    assertEquals("Ноябрь 2026", formatter.monthYear(month))
    assertEquals("09:12", formatter.time(dateTime))
  }

  @Test
  fun `month-only captions keep the stand-alone month in both languages`() {
    val english = AppDateFormatter(Locale.ENGLISH)
    val russian = AppDateFormatter(Locale.forLanguageTag("ru"))
    assertEquals("Nov", english.month(date))
    assertEquals("нояб.", russian.month(date))
    assertEquals("дек.", russian.month(LocalDate.of(2026, 12, 14)))
    assertEquals("май", russian.month(LocalDate.of(2026, 5, 14)))
    assertEquals("март", russian.month(LocalDate.of(2026, 3, 14)))
    assertEquals("окт.", russian.month(LocalDate.of(2026, 10, 14)))
    assertEquals("июнь", russian.month(LocalDate.of(2026, 6, 14)))
    assertEquals("июль", russian.month(LocalDate.of(2026, 7, 14)))
  }

  @Test
  fun `a third system locale still gets English captions`() {
    val formatter = AppDateFormatter(Locale.GERMANY)
    assertEquals("Nov 30", formatter.short(date))
    assertEquals("November 2026", formatter.monthYear(month))
  }

  @Test
  fun `region subtag does not change the chosen pattern`() {
    val formatter = AppDateFormatter(Locale.forLanguageTag("ru-RU"))
    assertEquals("12 дек.", formatter.short(LocalDate.of(2026, 12, 12)))
  }
}
