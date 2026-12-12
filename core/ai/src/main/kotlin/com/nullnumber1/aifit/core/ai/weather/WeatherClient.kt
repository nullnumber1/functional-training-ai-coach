package com.nullnumber1.aifit.core.ai.weather

import com.nullnumber1.aifit.core.model.GeoPoint
import java.time.Instant
import java.time.ZoneId

/** Keyless forecast lookup for one place; null means the summary is unavailable (F17). */
fun interface WeatherClient {
  suspend fun forecast(point: GeoPoint, zone: ZoneId, target: Instant): WeatherForecast?
}
