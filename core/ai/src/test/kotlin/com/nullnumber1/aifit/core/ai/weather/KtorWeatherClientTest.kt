package com.nullnumber1.aifit.core.ai.weather

import com.nullnumber1.aifit.core.model.GeoPoint
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking

/** Every forecast is synthetic; no request leaves the test JVM. */
class KtorWeatherClientTest {
  private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
  private val target = Instant.parse("2026-12-06T10:00:00Z")
  private val zone = ZoneId.of("UTC")

  private val forecastJson =
    """{"hourly":{"time":["2026-12-06T09:00","2026-12-06T10:00","2026-12-06T11:00"],""" +
      """"temperature_2m":[26.4,28.3,29.0],"apparent_temperature":[29.0,31.2,32.0],""" +
      """"wind_speed_10m":[5.0,6.4,7.0],"wind_gusts_10m":[9.0,11.2,12.0],""" +
      """"precipitation_probability":[5,10,20],"precipitation":[0.0,0.0,1.2],""" +
      """"uv_index":[6.0,7.2,7.5]},"daily":{"sunset":["2026-12-06T21:40"]}}"""

  @Test
  fun `the hour containing the target time is parsed`() = runBlocking {
    val engine = MockEngine { respond(forecastJson, HttpStatusCode.OK, jsonHeaders) }
    assertEquals(
      sampleForecast(),
      KtorWeatherClient(engine).forecast(GeoPoint(52.52, 13.4), zone, target),
    )
  }

  private fun withField(original: String, replacement: String): String {
    check(original in forecastJson) { "Missing fixture field: $original" }
    return forecastJson.replace(original, replacement)
  }

  @Test
  fun `a null sunset element drops only sunset`() = runBlocking {
    val engine = MockEngine {
      respond(
        withField(
          """{"sunset":["2026-12-06T21:40"]}""",
          """{"sunset":[null]}""",
        ),
        HttpStatusCode.OK,
        jsonHeaders,
      )
    }
    val forecast = KtorWeatherClient(engine).forecast(GeoPoint(52.52, 13.4), zone, target)
    assertEquals(sampleForecast().copy(sunset = null), forecast)
    val line = WeatherSummaryRenderer.render(checkNotNull(forecast), target, zone)
    assert("sunset" !in line) { line }
    assert("UV 7" in line) { line }
  }

  @Test
  fun `a null sunset array drops only sunset`() = runBlocking {
    val engine = MockEngine {
      respond(
        withField(
          ""","daily":{"sunset":["2026-12-06T21:40"]}""",
          ""","daily":{"sunset":null}""",
        ),
        HttpStatusCode.OK,
        jsonHeaders,
      )
    }
    val forecast = KtorWeatherClient(engine).forecast(GeoPoint(52.52, 13.4), zone, target)
    assertEquals(sampleForecast().copy(sunset = null), forecast)
    val line = WeatherSummaryRenderer.render(checkNotNull(forecast), target, zone)
    assert("sunset" !in line) { line }
    assert("wind 6 m/s" in line) { line }
  }

  @Test
  fun `a missing daily object drops only sunset`() = runBlocking {
    val engine = MockEngine {
      respond(
        forecastJson.replace(""","daily":{"sunset":["2026-12-06T21:40"]}""", ""),
        HttpStatusCode.OK,
        jsonHeaders,
      )
    }
    assertEquals(
      sampleForecast().copy(sunset = null),
      KtorWeatherClient(engine).forecast(GeoPoint(52.52, 13.4), zone, target),
    )
  }

  @Test
  fun `a wrong typed used hourly value drops only that field`() = runBlocking {
    val engine = MockEngine {
      respond(
        withField(
          ""","uv_index":[6.0,7.2,7.5]""",
          ""","uv_index":[6.0,"N/A",7.5]""",
        ),
        HttpStatusCode.OK,
        jsonHeaders,
      )
    }
    val forecast = KtorWeatherClient(engine).forecast(GeoPoint(52.52, 13.4), zone, target)
    assertEquals(sampleForecast().copy(uvIndex = null), forecast)
    val line = WeatherSummaryRenderer.render(checkNotNull(forecast), target, zone)
    assert("UV" !in line) { line }
    assert("sunset 21:40" in line) { line }
  }

  @Test
  fun `a wrong typed value in an unused hour does not affect the target hour`() = runBlocking {
    val engine = MockEngine {
      respond(
        withField(
          ""","uv_index":[6.0,7.2,7.5]""",
          ""","uv_index":["N/A",7.2,7.5]""",
        ),
        HttpStatusCode.OK,
        jsonHeaders,
      )
    }
    assertEquals(
      sampleForecast(),
      KtorWeatherClient(engine).forecast(GeoPoint(52.52, 13.4), zone, target),
    )
  }

  @Test
  fun `a null used hourly value drops only that field`() = runBlocking {
    val engine = MockEngine {
      respond(
        withField(
          ""","apparent_temperature":[29.0,31.2,32.0]""",
          ""","apparent_temperature":[29.0,null,32.0]""",
        ),
        HttpStatusCode.OK,
        jsonHeaders,
      )
    }
    val forecast = KtorWeatherClient(engine).forecast(GeoPoint(52.52, 13.4), zone, target)
    assertEquals(sampleForecast().copy(apparentTemperature = null), forecast)
    val line = WeatherSummaryRenderer.render(checkNotNull(forecast), target, zone)
    assert("feels" !in line) { line }
    assert("sunset 21:40" in line) { line }
  }

  @Test
  fun `a non finite optional value drops only that field`() = runBlocking {
    val engine = MockEngine {
      respond(
        withField(
          ""","uv_index":[6.0,7.2,7.5]""",
          ""","uv_index":[6.0,1e999,7.5]""",
        ),
        HttpStatusCode.OK,
        jsonHeaders,
      )
    }
    val forecast = KtorWeatherClient(engine).forecast(GeoPoint(52.52, 13.4), zone, target)
    assertEquals(sampleForecast().copy(uvIndex = null), forecast)
    val line = WeatherSummaryRenderer.render(checkNotNull(forecast), target, zone)
    assert("UV" !in line) { line }
    assert("sunset 21:40" in line) { line }
  }

  @Test
  fun `a non finite temperature is unavailable`() = runBlocking {
    val engine = MockEngine {
      respond(
        withField(
          ""","temperature_2m":[26.4,28.3,29.0]""",
          ""","temperature_2m":[26.4,1e999,29.0]""",
        ),
        HttpStatusCode.OK,
        jsonHeaders,
      )
    }
    assertEquals(null, KtorWeatherClient(engine).forecast(GeoPoint(52.52, 13.4), zone, target))
  }

  @Test
  fun `missing required arrays are unavailable`() = runBlocking {
    val engine = MockEngine {
      respond(
        """{"hourly":{"time":["2026-12-06T09:00"],"temperature_2m":[26.4]}}""",
        HttpStatusCode.OK,
        jsonHeaders,
      )
    }
    assertEquals(null, KtorWeatherClient(engine).forecast(GeoPoint(52.52, 13.4), zone, target))
  }

  @Test
  fun `coordinates are rounded and use dot decimals under a ru locale`() = runBlocking {
    val previous = Locale.getDefault()
    Locale.setDefault(Locale.forLanguageTag("ru-RU"))
    val engine = MockEngine { respond(forecastJson, HttpStatusCode.OK, jsonHeaders) }
    try {
      KtorWeatherClient(engine).forecast(GeoPoint(52.52001, -0.001), zone, target)
    } finally {
      Locale.setDefault(previous)
    }

    val url = engine.requestHistory.single().url.toString()
    assert(url.contains("latitude=52.52")) { url }
    assert(url.contains("longitude=0.00")) { url }
    assert(!url.contains(",")) { url }
    assert(url.contains("wind_speed_unit=ms")) { url }
    assert(url.contains("timezone=UTC")) { url }
    assert(url.contains("start_date=2026-12-06")) { url }
    assert(url.contains("end_date=2026-12-06")) { url }
    assert(url.contains("daily=sunset")) { url }
    assert(url.contains("precipitation_probability")) { url }
  }

  @Test
  fun `an http error is unavailable`() = runBlocking {
    val engine = MockEngine { respond("{}", HttpStatusCode.InternalServerError, jsonHeaders) }
    assertEquals(null, KtorWeatherClient(engine).forecast(GeoPoint(52.52, 13.4), zone, target))
  }

  @Test
  fun `malformed json is unavailable`() = runBlocking {
    val engine = MockEngine { respond("{broken", HttpStatusCode.OK, jsonHeaders) }
    assertEquals(null, KtorWeatherClient(engine).forecast(GeoPoint(52.52, 13.4), zone, target))
  }

  @Test
  fun `coordinates outside the valid range are unavailable`() = runBlocking {
    val engine = MockEngine { respond(forecastJson, HttpStatusCode.OK, jsonHeaders) }
    val client = KtorWeatherClient(engine)
    assertEquals(null, client.forecast(GeoPoint(91.0, 13.4), zone, target))
    assertEquals(null, client.forecast(GeoPoint(52.52, 181.0), zone, target))
    assertEquals(0, engine.requestHistory.size)
  }

  @Test
  fun `a timeout is reported and three second timeouts are configured`() = runBlocking {
    val engine = MockEngine { throw HttpRequestTimeoutException("slow", 3_000L, null) }
    val client = KtorWeatherClient(engine)
    assertEquals(null, client.forecast(GeoPoint(52.52, 13.4), zone, target))
    assertEquals(WEATHER_TIMEOUT_MS, client.timeoutConfig.requestTimeoutMillis)
    assertEquals(WEATHER_TIMEOUT_MS, client.timeoutConfig.connectTimeoutMillis)
    assertEquals(WEATHER_TIMEOUT_MS, client.timeoutConfig.socketTimeoutMillis)
  }

  @Test
  fun `cancellation is rethrown`() {
    runBlocking {
      val engine = MockEngine { throw CancellationException("cancelled") }
      assertFailsWith<CancellationException> {
        KtorWeatherClient(engine).forecast(GeoPoint(52.52, 13.4), zone, target)
      }
    }
  }

  @Test
  fun `an open meteo error body is unavailable`() = runBlocking {
    val engine = MockEngine {
      respond(
        """{"error":true,"reason":"Latitude out of range"}""",
        HttpStatusCode.BadRequest,
        jsonHeaders,
      )
    }
    assertEquals(null, KtorWeatherClient(engine).forecast(GeoPoint(52.52, 13.4), zone, target))
  }
}
