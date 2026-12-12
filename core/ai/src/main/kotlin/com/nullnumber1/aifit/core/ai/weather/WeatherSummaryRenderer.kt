package com.nullnumber1.aifit.core.ai.weather

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** Formats one forecast as the single Weather line of the Place section (F17). */
object WeatherSummaryRenderer {
  const val UNAVAILABLE = "Weather: unavailable"
  private val clockTime = DateTimeFormatter.ofPattern("HH:mm")

  fun render(forecast: WeatherForecast, target: Instant, zone: ZoneId): String {
    val parts = mutableListOf<String>()
    parts += "${whole(forecast.temperature)} \u00b0C"
    forecast.apparentTemperature?.let { parts += "feels ${whole(it)} \u00b0C" }
    val wind = forecast.windSpeed?.let { "wind ${whole(it)} m/s" }
    if (wind != null) {
      parts += wind + forecast.windGusts?.let { " gusts ${whole(it)}" }.orEmpty()
    } else {
      forecast.windGusts?.let { parts += "gusts ${whole(it)} m/s" }
    }
    forecast.precipitationProbability?.let { parts += "rain ${whole(it.toDouble())} %" }
    forecast.precipitation
      ?.takeIf { it > 0.0 }
      ?.let {
        parts += "${String.format(Locale.US, "%.1f", it)} mm"
      }
    forecast.uvIndex?.let { parts += "UV ${whole(it)}" }
    forecast.sunset?.let { parts += "sunset ${clockTime.format(it)}" }
    return "Weather at ${clockTime.format(target.atZone(zone).toLocalDateTime())}: " +
      parts.joinToString(", ")
  }

  /** Integers for degrees, wind speed, percent and UV, with an ASCII minus for negatives. */
  private fun whole(value: Double): Int = value.roundToInt()
}
