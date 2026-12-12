package com.nullnumber1.aifit.core.ai.weather

import java.time.LocalTime

/** One forecast hour for a place with weather enabled (F17). */
data class WeatherForecast(
  val temperature: Double,
  val apparentTemperature: Double? = null,
  val windSpeed: Double? = null,
  val windGusts: Double? = null,
  val precipitationProbability: Int? = null,
  val precipitation: Double? = null,
  val uvIndex: Double? = null,
  val sunset: LocalTime? = null,
)
