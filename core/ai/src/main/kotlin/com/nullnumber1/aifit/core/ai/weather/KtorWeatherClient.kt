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
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

internal const val WEATHER_ENDPOINT = "https://api.open-meteo.com/v1/forecast"
internal const val WEATHER_TIMEOUT_MS = 3_000L
private const val LATITUDE_LIMIT = 90.0
private const val LONGITUDE_LIMIT = 180.0
private const val HOURLY_FIELDS =
  "temperature_2m,apparent_temperature,wind_speed_10m,wind_gusts_10m," +
    "precipitation_probability,precipitation,uv_index"

private val wireJson = Json { ignoreUnknownKeys = true }
private val hourKey = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:00")

@Serializable
private data class ForecastResponse(val hourly: HourlyDto? = null, val daily: DailyDto? = null)

@Serializable
private data class HourlyDto(
  val time: List<String> = emptyList(),
  @SerialName("temperature_2m") val temperature: List<Double?>? = null,
  @SerialName("apparent_temperature") val apparentTemperature: List<Double?>? = null,
  @SerialName("wind_speed_10m") val windSpeed: List<Double?>? = null,
  @SerialName("wind_gusts_10m") val windGusts: List<Double?>? = null,
  @SerialName("precipitation_probability") val precipitationProbability: List<Int?>? = null,
  val precipitation: List<Double?>? = null,
  @SerialName("uv_index") val uvIndex: List<Double?>? = null,
)

@Serializable private data class DailyDto(val sunset: List<String> = emptyList())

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
        val payload = wireJson.decodeFromString<ForecastResponse>(response.bodyAsText())
        val hourly = payload.hourly
        val key = hourKey.format(target.atZone(zone).toLocalDateTime())
        val index = hourly?.time?.indexOf(key) ?: -1
        val temperature = hourly?.temperature?.getOrNull(index)
        if (temperature == null) {
          null
        } else {
          WeatherForecast(
            temperature = temperature,
            apparentTemperature = hourly.apparentTemperature?.getOrNull(index),
            windSpeed = hourly.windSpeed?.getOrNull(index),
            windGusts = hourly.windGusts?.getOrNull(index),
            precipitationProbability = hourly.precipitationProbability?.getOrNull(index),
            precipitation = hourly.precipitation?.getOrNull(index),
            uvIndex = hourly.uvIndex?.getOrNull(index),
            sunset = payload.daily?.sunset?.firstOrNull()?.let(::sunsetTime),
          )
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

private fun sunsetTime(value: String): LocalTime? =
  try {
    LocalDateTime.parse(value).toLocalTime()
  } catch (_: DateTimeParseException) {
    null
  }
