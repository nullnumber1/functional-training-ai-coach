package com.nullnumber1.aifit.core.ai.weather

import com.nullnumber1.aifit.core.model.GeoPoint
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

internal fun sampleForecast() =
  WeatherForecast(
    temperature = 28.3,
    apparentTemperature = 31.2,
    windSpeed = 6.4,
    windGusts = 11.2,
    precipitationProbability = 10,
    precipitation = 0.0,
    uvIndex = 7.2,
    sunset = LocalTime.of(21, 40),
  )

/** Counts lookups so request-assembly tests can prove when a forecast is, or is not, fetched. */
internal class FakeWeather(private val result: WeatherForecast? = null) : WeatherClient {
  var calls: Int = 0
    private set

  var lastPoint: GeoPoint? = null
    private set

  override suspend fun forecast(point: GeoPoint, zone: ZoneId, target: Instant): WeatherForecast? {
    calls++
    lastPoint = point
    return result
  }
}
