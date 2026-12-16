package com.nullnumber1.aifit.core.ui.component.chart

import java.util.Locale
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Test

/** Property checks that a chart caption changes only its punctuation when the locale changes. */
class ChartFormatPropertyTest {
  private val russian = Locale.forLanguageTag("ru")
  private val english = Locale.ENGLISH

  /** Ten thousand values per case: fixed edges plus seeded draws from each documented range. */
  private fun sample(): List<Float> {
    val random = Random(SEED)
    val edges = listOf(0.0, -0.0, 0.05, 0.049, 0.95, 0.995, 1e-9, 999.95, 1000.0)
    return (edges +
        List(SAMPLE_SIZE - edges.size) {
          when (random.nextInt(4)) {
            0 -> random.nextInt(10_001).toDouble()
            1 -> random.nextInt(2_001) * QUARTER
            2 -> random.nextInt(1_001) * HALF
            else -> random.nextDouble(0.0, 1000.0)
          }
        })
      .map { it.toFloat() }
  }

  @Test
  fun `chart captions for the same value differ only by decimal separator and grouping`() {
    for (value in sample()) {
      val russianCaption = formatChartValue(value, russian)
      val englishCaption = formatChartValue(value, english)
      assertEquals(
        "value=$value ru=$russianCaption en=$englishCaption",
        englishCaption.withoutGrouping(),
        russianCaption.withoutGrouping(),
      )
    }
  }

  @Test
  fun `bar captions keep the locale punctuation when the raw value is used`() {
    for (value in sample()) {
      val russianCaption = formatBarValue(value, { formatChartValue(it, russian) }, { it })
      val englishCaption = formatBarValue(value, { formatChartValue(it, english) }, { it })
      assertEquals(
        "value=$value ru=$russianCaption en=$englishCaption",
        englishCaption.withoutGrouping(),
        russianCaption.withoutGrouping(),
      )
    }
  }

  private fun String.withoutGrouping(): String =
    replace(',', '.').filterNot { it.isWhitespace() || it == NBSP || it == NARROW_NBSP }

  private companion object {
    const val SEED = 426
    const val SAMPLE_SIZE = 10_000
    const val QUARTER = 0.25
    const val HALF = 0.5
    const val NBSP = '\u00a0'
    const val NARROW_NBSP = '\u202f'
  }
}
