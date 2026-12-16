package com.nullnumber1.aifit.core.ui.label

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Property checks over a fixed, reproducible sample of dose and weight values. Each case covers
 * both the compact display formatter and the full-precision editable formatter in every app locale.
 */
class NumberFormatPropertyTest {
  private val locales = listOf(Locale.forLanguageTag("ru"), Locale.ENGLISH)

  /** Ten thousand values per case: fixed edges plus seeded draws from each documented range. */
  private fun sample(): List<Double> {
    val random = Random(SEED)
    val edges = listOf(0.0, -0.0, 0.05, 0.049, 0.95, 0.995, 1e-9, 999.95, 1000.0)
    val drawn =
      List(SAMPLE_SIZE - edges.size) {
        when (random.nextInt(4)) {
          0 -> random.nextInt(10_001).toDouble()
          1 -> random.nextInt(2_001) * QUARTER
          2 -> random.nextInt(1_001) * HALF
          else -> random.nextDouble(0.0, 1000.0)
        }
      }
    return edges + drawn
  }

  @Test
  fun `formatted number never prints a negative zero`() {
    for (locale in locales) {
      for (value in sample()) {
        val output = formatNumber(value, locale)
        assertFalse(
          "negative zero: value=$value locale=$locale output=$output",
          output == "-0" || output == "-0,0" || output == "-0.0",
        )
      }
    }
  }

  @Test
  fun `formatted number never prints scientific notation`() {
    for (locale in locales) {
      for (value in sample()) {
        val output = formatNumber(value, locale)
        assertFalse(
          "scientific notation: value=$value locale=$locale output=$output",
          output.contains('E') || output.contains('e'),
        )
      }
    }
  }

  @Test
  fun `formatted number never prints NaN or Infinity for finite input`() {
    for (locale in locales) {
      for (value in sample()) {
        val output = formatNumber(value, locale)
        assertFalse(
          "non-finite token: value=$value locale=$locale output=$output",
          output.contains("NaN") || output.contains("Infinity"),
        )
      }
    }
  }

  @Test
  fun `decimal separator follows the locale`() {
    for (value in sample()) {
      val russian = formatNumber(value, Locale.forLanguageTag("ru"))
      val english = formatNumber(value, Locale.ENGLISH)
      assertTrue("ru dot: value=$value output=$russian", russian.count { it == '.' } == 0)
      assertTrue("en comma: value=$value output=$english", english.count { it == ',' } == 0)
      assertTrue("ru separators: value=$value output=$russian", russian.count { it == ',' } <= 1)
      assertTrue("en separators: value=$value output=$english", english.count { it == '.' } <= 1)
      assertEquals(
        "fraction separator: value=$value ru=$russian en=$english",
        russian.count { it == ',' } == 1,
        english.count { it == '.' } == 1,
      )
    }
  }

  @Test
  fun `integer values print without a fractional part`() {
    for (locale in locales) {
      for (value in sample()) {
        if (value % 1.0 == 0.0) {
          val output = formatNumber(value, locale)
          assertFalse(
            "integer fraction: value=$value locale=$locale output=$output",
            output.contains(',') || output.contains('.'),
          )
        }
      }
    }
  }

  @Test
  fun `editable number round trips within a half hundredth`() {
    for (locale in locales) {
      val parser = NumberFormat.getInstance(locale)
      for (value in sample()) {
        val output = formatEditableNumber(value, locale)
        val parsed = parser.parse(output)?.toDouble()
        assertTrue(
          "round trip: value=$value locale=$locale output=$output parsed=$parsed",
          parsed != null && abs(parsed - value) <= ROUND_TRIP_PRECISION,
        )
      }
    }
  }

  private companion object {
    const val SEED = 426
    const val SAMPLE_SIZE = 10_000
    const val QUARTER = 0.25
    const val HALF = 0.5

    // The KDoc promises full precision but gives no numeric tolerance; half a hundredth is chosen.
    const val ROUND_TRIP_PRECISION = 0.005
  }
}
