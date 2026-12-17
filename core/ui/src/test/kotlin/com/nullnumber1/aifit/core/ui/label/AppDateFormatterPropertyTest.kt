package com.nullnumber1.aifit.core.ui.label

import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Exhaustive checks for date captions over a common and a leap year. The expected month tables are
 * literals from the specification, never values read back from the formatter under test.
 */
class AppDateFormatterPropertyTest {

  private val cases =
    listOf(
      Case(Locale.forLanguageTag("ru"), russian = true),
      Case(Locale.ENGLISH, russian = false),
      Case(Locale.GERMAN, russian = false),
    )

  private val dates =
    listOf(2026, 2028).flatMap { year ->
      (1..12).flatMap { month ->
        val length = YearMonth.of(year, month).lengthOfMonth()
        (1..length).map { day -> LocalDate.of(year, month, day) }
      }
    }

  @Test
  fun `every caption contains letters from the expected alphabet`() {
    cases.forEach { case -> dates.forEach { date -> checkCaptionAlphabet(case, date) } }
  }

  private fun checkCaptionAlphabet(case: Case, date: LocalDate) {
    val captions =
      listOf(
        case.formatter.short(date),
        case.formatter.month(date),
        case.formatter.full(date),
        case.formatter.monthYear(YearMonth.from(date)),
      )
    captions.forEach { caption ->
      val where = "${case.locale} $date '$caption'"
      assertTrue(caption.any { it.isLetter() }, "$where must not be a bare number")
      caption
        .filter { it.isLetter() }
        .forEach { letter -> checkLetterAlphabet(case, where, letter) }
    }
  }

  private fun checkLetterAlphabet(case: Case, where: String, letter: Char) {
    if (case.russian) {
      assertTrue(letter in CYRILLIC, "$where has non-Cyrillic letter '$letter'")
    } else {
      assertTrue(letter in ASCII_LETTERS, "$where has non-ASCII letter '$letter'")
    }
  }

  @Test
  fun `standalone month matches the literal table for all twelve months`() {
    cases.forEach { case ->
      dates.forEach { date ->
        val expected =
          (if (case.russian) RU_STANDALONE_MONTHS else EN_SHORT_MONTHS)[date.monthValue - 1]
        val actual = case.formatter.month(date)
        assertEquals(expected, actual, "${case.locale} $date")
      }
    }
  }

  @Test
  fun `short caption carries the day and the format month`() {
    cases.forEach { case ->
      dates.forEach { date ->
        val short = case.formatter.short(date)
        val where = "${case.locale} $date"
        val tokens = short.split(' ')
        assertEquals(2, tokens.size, "$where short '$short' is not a day and a month")
        val dayToken = if (case.russian) tokens.first() else tokens.last()
        val monthToken = if (case.russian) tokens.last() else tokens.first()
        assertEquals(date.dayOfMonth.toString(), dayToken, "$where short '$short' has wrong day")
        val expected =
          (if (case.russian) RU_SHORT_FORMAT_MONTHS else EN_SHORT_MONTHS)[date.monthValue - 1]
        assertEquals(expected, monthToken, "$where short '$short' has wrong month")
      }
    }
  }

  @Test
  fun `month year starts uppercase and carries the year`() {
    cases.forEach { case ->
      dates.forEach { date ->
        val caption = case.formatter.monthYear(YearMonth.from(date))
        val where = "${case.locale} $date"
        assertTrue(
          caption.firstOrNull() in UPPERCASE_LETTERS,
          "$where '$caption' does not start with an uppercase letter",
        )
        assertTrue(caption.contains(date.year.toString()), "$where '$caption' has no year")
      }
    }
  }

  @Test
  fun `russian month year uses the nominative table`() {
    val case = cases.first { it.russian }
    dates.forEach { date ->
      val expected = "${RU_NOMINATIVE_MONTHS[date.monthValue - 1]} ${date.year}"
      val actual = case.formatter.monthYear(YearMonth.from(date))
      assertEquals(expected, actual, "${case.locale} $date")
    }
  }

  @Test
  fun `full caption carries the year and the russian suffix`() {
    cases.forEach { case ->
      dates.forEach { date ->
        val caption = case.formatter.full(date)
        val where = "${case.locale} $date"
        assertTrue(caption.contains(date.year.toString()), "$where '$caption' has no year")
        if (case.russian) {
          assertTrue(caption.endsWith(" г."), "$where '$caption' has no ' г.' suffix")
        }
      }
    }
  }

  private data class Case(val locale: Locale, val russian: Boolean) {
    val formatter: AppDateFormatter = AppDateFormatter(locale)
  }

  private companion object {
    val CYRILLIC: CharRange = '\u0400'..'\u04FF'
    val ASCII_LETTERS: Set<Char> = (('A'..'Z') + ('a'..'z')).toSet()
    val UPPERCASE_LETTERS: Set<Char> = (('A'..'Z') + ('А'..'Я')).toSet()

    // Stand-alone (LLL) forms: March, May, June and July are full words in CLDR.
    val RU_STANDALONE_MONTHS =
      listOf(
        "янв.",
        "февр.",
        "март",
        "апр.",
        "май",
        "июнь",
        "июль",
        "авг.",
        "сент.",
        "окт.",
        "нояб.",
        "дек.",
      )
    // Format (MMM) forms: the genitive is correct after a day number.
    val RU_SHORT_FORMAT_MONTHS =
      listOf(
        "янв.",
        "февр.",
        "мар.",
        "апр.",
        "мая",
        "июн.",
        "июл.",
        "авг.",
        "сент.",
        "окт.",
        "нояб.",
        "дек.",
      )
    val EN_SHORT_MONTHS =
      listOf(
        "Jan",
        "Feb",
        "Mar",
        "Apr",
        "May",
        "Jun",
        "Jul",
        "Aug",
        "Sep",
        "Oct",
        "Nov",
        "Dec",
      )
    val RU_NOMINATIVE_MONTHS =
      listOf(
        "Январь",
        "Февраль",
        "Март",
        "Апрель",
        "Май",
        "Июнь",
        "Июль",
        "Август",
        "Сентябрь",
        "Октябрь",
        "Ноябрь",
        "Декабрь",
      )
  }
}
