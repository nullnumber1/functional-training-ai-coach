package com.nullnumber1.aifit.core.ui.component.chart

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class ChartFormatTest {

  private val pointPattern = "%1\$s on %2\$s"

  @Test
  fun `chart value keeps a short decimal representation`() {
    assertEquals("60", formatChartValue(60f, Locale.ENGLISH))
    assertEquals("62.3", formatChartValue(62.3f, Locale.ENGLISH))
  }

  @Test
  fun `bar caption is rounded before the unit is added`() {
    val kgLabel: (Float) -> String = { "${formatChartValue(it, Locale.ENGLISH)} kg" }

    assertEquals("3", formatBarValue(3.4f, valueLabel = { formatChartValue(it, Locale.ENGLISH) }))
    assertEquals("3 kg", formatBarValue(3.4f, kgLabel))
    assertEquals("4 kg", formatBarValue(3.6f, kgLabel))
  }

  @Test
  fun `raw bar caption keeps the decimal when the caller asks for it`() {
    val kmLabel: (Float) -> String = { "${formatChartValue(it, Locale.ENGLISH)} km" }

    assertEquals("12.4 km", formatBarValue(12.4f, kmLabel, { it }))
    assertEquals("0.4 km", formatBarValue(0.4f, kmLabel, { it }))
  }

  @Test
  fun `spoken description pairs every value with its caption and unit`() {
    val kgLabel: (Float) -> String = { "${formatChartValue(it, Locale.ENGLISH)} kg" }

    val description =
      chartSpokenDescription(
        listOf(ChartPoint("Nov 30", 60f), ChartPoint("Dec 12", 65.5f)),
        kgLabel,
        pointPattern,
      )

    assertEquals("60 kg on Nov 30, 65.5 kg on Dec 12", description)
  }

  @Test
  fun `spoken description skips non-finite values and blank captions`() {
    val minLabel: (Float) -> String = { "${formatChartValue(it, Locale.ENGLISH)} min" }

    val description =
      chartSpokenDescription(
        listOf(
          ChartPoint("", 0f),
          ChartPoint("1", 3f),
          ChartPoint("2", Float.NaN),
          ChartPoint("3", 4f),
        ),
        minLabel,
        pointPattern,
      )

    assertEquals("0 min, 3 min on 1, 4 min on 3", description)
  }
}
