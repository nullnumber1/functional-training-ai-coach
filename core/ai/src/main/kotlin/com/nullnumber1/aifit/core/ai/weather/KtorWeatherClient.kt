package com.nullnumber1.aifit.core.ai.weather

import com.nullnumber1.aifit.core.model.GeoPoint
import com.nullnumber1.aifit.core.model.roundedToTwoDecimals
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import java.io.IOException
import java.net.SocketTimeoutException
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal const val WEATHER_ENDPOINT = "https://api.open-meteo.com/v1/forecast"
internal const val WEATHER_TIMEOUT_MS = 3_000L
private const val LATITUDE_LIMIT = 90.0
private const val LONGITUDE_LIMIT = 180.0
private const val HOURLY_FIELDS =
  "temperature_2m,apparent_temperature,wind_speed_10m,wind_gusts_10m," +
    "precipitation_probability,precipitation,uv_index"

private val hourKey = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:00")

/** Ktor client for the keyless Open-Meteo forecast API; tests supply a `MockEngine`. */
class KtorWeatherClient(engine: HttpClientEngine) : WeatherClient {
  internal val timeoutConfig =
    HttpTimeoutConfig().apply {
      connectTimeoutMillis = WEATHER_TIMEOUT_MS
      requestTimeoutMillis = WEATHER_TIMEOUT_MS
      socketTimeoutMillis = WEATHER_TIMEOUT_MS
    }

  private val client =
    HttpClient(engine) {
      install(HttpTimeout) {
        connectTimeoutMillis = timeoutConfig.connectTimeoutMillis
        requestTimeoutMillis = timeoutConfig.requestTimeoutMillis
        socketTimeoutMillis = timeoutConfig.socketTimeoutMillis
      }
    }

  override suspend fun forecast(
    point: GeoPoint,
    zone: ZoneId,
    target: Instant,
  ): WeatherForecast? {
    if (
      point.lat !in -LATITUDE_LIMIT..LATITUDE_LIMIT ||
        point.lon !in -LONGITUDE_LIMIT..LONGITUDE_LIMIT
    ) {
      return null
    }
    return try {
      val rounded = point.roundedToTwoDecimals()
      val date = target.atZone(zone).toLocalDate()
      val response =
        client.get(WEATHER_ENDPOINT) {
          parameter("latitude", decimal(rounded.lat))
          parameter("longitude", decimal(rounded.lon))
          parameter("hourly", HOURLY_FIELDS)
          parameter("daily", "sunset")
          parameter("wind_speed_unit", "ms")
          parameter("timezone", zone.id)
          parameter("start_date", date.toString())
          parameter("end_date", date.toString())
        }
      if (!response.status.isSuccess()) {
        null
      } else {
        // Optional parts are read at the target index only: a bad value elsewhere must not
        // invalidate the forecast, and a bad value in one field must not affect the others.
        val payload = Json.parseToJsonElement(response.bodyAsText()) as? JsonObject
        val hourly = payload?.get("hourly") as? JsonObject
        val key = hourKey.format(target.atZone(zone).toLocalDateTime())
        hourly?.let { hours ->
          val index = hours.array("time")?.indexOfHour(key) ?: -1
          hours.numberAt("temperature_2m", index)?.let { temperature ->
            WeatherForecast(
              temperature = temperature,
              apparentTemperature = hours.numberAt("apparent_temperature", index),
              windSpeed = hours.numberAt("wind_speed_10m", index),
              windGusts = hours.numberAt("wind_gusts_10m", index),
              precipitationProbability = hours.intAt("precipitation_probability", index),
              precipitation = hours.numberAt("precipitation", index),
              uvIndex = hours.numberAt("uv_index", index),
              sunset = payload.sunset(),
            )
          }
        }
      }
    } catch (cancellation: CancellationException) {
      throw cancellation
    } catch (_: HttpRequestTimeoutException) {
      null
    } catch (_: SocketTimeoutException) {
      null
    } catch (_: SerializationException) {
      null
    } catch (_: IOException) {
      null
    } catch (
      // Failure boundary: an unexpected transport issue must still produce an explicit state.
      @Suppress("TooGenericExceptionCaught") _: Exception,) {
      null
    }
  }
}

private fun decimal(value: Double): String = String.format(Locale.US, "%.2f", value)

private fun JsonObject.array(name: String): JsonArray? = this[name] as? JsonArray

private fun JsonArray.indexOfHour(key: String): Int = indexOfFirst {
  it is JsonPrimitive && it.isString && it.content == key
}

/** A missing, null, non-numeric or non-finite value is absent; it never fails the payload. */
private fun JsonArray.numberAt(index: Int): Double? {
  val element = getOrNull(index) as? JsonPrimitive
  return element?.takeIf { !it.isString }?.content?.toDoubleOrNull()?.takeIf { it.isFinite() }
}

private fun JsonObject.numberAt(name: String, index: Int): Double? = array(name)?.numberAt(index)

private fun JsonObject.intAt(name: String, index: Int): Int? =
  numberAt(name, index)?.takeIf { it % 1.0 == 0.0 }?.toInt()

private fun JsonObject.sunset(): LocalTime? {
  val value = (this["daily"] as? JsonObject)?.array("sunset")?.firstOrNull() as? JsonPrimitive
  return value?.takeIf { it.isString }?.content?.let(::sunsetTime)
}

private fun sunsetTime(value: String): LocalTime? =
  try {
    LocalDateTime.parse(value).toLocalTime()
  } catch (_: DateTimeParseException) {
    null
  }
