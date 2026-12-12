package com.nullnumber1.aifit.core.data.geocoding

import com.nullnumber1.aifit.core.model.GeoPoint
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking

/** Open-Meteo geocoding is covered by recorded synthetic responses only. */
class KtorGeocodingClientTest {
  private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")

  @Test
  fun `a response keeps name region country and coordinates`() = runBlocking {
    val engine = MockEngine { respond(BERLIN_BODY, HttpStatusCode.OK, jsonHeaders) }
    val client = KtorGeocodingClient(engine)

    assertEquals(
      GeocodingOutcome.Found(
        listOf(GeocodingMatch("Berlin", "Berlin", "Germany", GeoPoint(52.52, 13.405))),
      ),
      client.search("Berlin"),
    )
    assertEquals("Berlin", engine.requestHistory.single().url.parameters["name"])
  }

  @Test
  fun `an empty result and a server error are different outcomes`() = runBlocking {
    val empty =
      KtorGeocodingClient(MockEngine { respond(EMPTY_BODY, HttpStatusCode.OK, jsonHeaders) })
    assertEquals(GeocodingOutcome.Empty, empty.search("nowhere"))

    val broken =
      KtorGeocodingClient(
        MockEngine { respond("{}", HttpStatusCode.InternalServerError, jsonHeaders) },
      )
    assertEquals(GeocodingOutcome.Failed, broken.search("Berlin"))
  }

  @Test
  fun `a timeout is reported and request timeouts are configured`() = runBlocking {
    val engine = MockEngine { throw HttpRequestTimeoutException("slow", 10_000L, null) }
    val client = KtorGeocodingClient(engine)

    assertEquals(GeocodingOutcome.Timeout, client.search("Berlin"))
    assertEquals(10_000L, client.timeoutConfig.requestTimeoutMillis)
    assertEquals(10_000L, client.timeoutConfig.connectTimeoutMillis)
  }

  private companion object {
    const val BERLIN_BODY =
      """{"results":[{"name":"Berlin","latitude":52.52,"longitude":13.405,"admin1":"Berlin","country":"Germany","id":1}]}"""
    const val EMPTY_BODY = """{}"""
  }
}
