package com.nullnumber1.aifit.core.ai.weather

import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

/** The single Weather line is an AI-context string, not visible UI text. */
class WeatherSummaryRendererTest {
  private val target = Instant.parse("2026-12-06T10:00:00Z")
  private val zone = ZoneId.of("UTC")

  @Test
  fun `all available fields render as one line in the documented order`() {
    assertEquals(
      "Weather at 10:00: 28 °C, feels 31 °C, wind 6 m/s gusts 11, rain 10 %, UV 7, sunset 21:40",
      WeatherSummaryRenderer.render(sampleForecast(), target, zone),
    )
  }

  @Test
  fun `precipitation above zero appears once with one decimal`() {
    val forecast = sampleForecast().copy(precipitation = 1.26)
    val line = WeatherSummaryRenderer.render(forecast, target, zone)
    assertEquals(1, line.split(" mm").size - 1)
    assert("1.3 mm" in line) { line }
    assert("rain 10 %" in line) { line }
  }

  @Test
  fun `missing fields are omitted`() {
    val line = WeatherSummaryRenderer.render(WeatherForecast(28.0), target, zone)
    assertEquals("Weather at 10:00: 28 °C", line)
  }

  @Test
  fun `gusts without wind speed keep the unit`() {
    val line = WeatherSummaryRenderer.render(WeatherForecast(28.0, windGusts = 11.2), target, zone)
    assertEquals("Weather at 10:00: 28 °C, gusts 11 m/s", line)
  }

  @Test
  fun `negative values use an ascii minus`() {
    val line = WeatherSummaryRenderer.render(WeatherForecast(-3.7), target, zone)
    assertEquals("Weather at 10:00: -4 °C", line)
  }

  @Test
  fun `unavailable is a fixed line`() {
    assertEquals("Weather: unavailable", WeatherSummaryRenderer.UNAVAILABLE)
  }
}
