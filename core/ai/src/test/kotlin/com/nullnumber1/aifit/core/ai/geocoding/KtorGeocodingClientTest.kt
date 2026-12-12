package com.nullnumber1.aifit.core.ai.geocoding

import com.nullnumber1.aifit.core.model.GeoPoint
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest

/** All geocoding responses are synthetic; no request leaves the test JVM. */
class KtorGeocodingClientTest {
  private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")

  @Test
  fun `a hit keeps name region country and coordinates and drops invalid coordinates`() =
    runBlocking {
      val engine = MockEngine {
        respond(
          """{"results":[{"name":"Berlin","latitude":52.52,"longitude":13.405,""" +
            """"admin1":"Berlin","country":"Germany","id":1},""" +
            """{"name":"Invalid","latitude":null,"longitude":13.4}]}""",
          HttpStatusCode.OK,
          jsonHeaders,
        )
      }

      assertEquals(
        GeocodingOutcome.Found(
          listOf(GeocodingMatch("Berlin", "Berlin", "Germany", GeoPoint(52.52, 13.405))),
        ),
        KtorGeocodingClient(engine).search("Berlin", "en"),
      )
    }

  @Test
  fun `null region and country stay null`() = runBlocking {
    val engine = MockEngine {
      respond(
        """{"results":[{"name":"Springfield","latitude":39.8,"longitude":-89.6,"admin1":null,"country":null}]}""",
        HttpStatusCode.OK,
        jsonHeaders,
      )
    }

    assertEquals(
      GeocodingOutcome.Found(
        listOf(GeocodingMatch("Springfield", null, null, GeoPoint(39.8, -89.6))),
      ),
      KtorGeocodingClient(engine).search("Springfield", "en"),
    )
  }

  @Test
  fun `a missing results key means zero hits`() = runBlocking {
    val client = KtorGeocodingClient(MockEngine { respond("{}", HttpStatusCode.OK, jsonHeaders) })
    assertEquals(GeocodingOutcome.Empty, client.search("nowhere", "en"))
  }

  @Test
  fun `a server error is a failure`() = runBlocking {
    val client =
      KtorGeocodingClient(
        MockEngine { respond("{}", HttpStatusCode.InternalServerError, jsonHeaders) },
      )
    assertEquals(GeocodingOutcome.Failed, client.search("Berlin", "en"))
  }

  @Test
  fun `malformed json is a failure`() = runBlocking {
    val client =
      KtorGeocodingClient(MockEngine { respond("{broken", HttpStatusCode.OK, jsonHeaders) })
    assertEquals(GeocodingOutcome.Failed, client.search("Berlin", "en"))
  }

  @Test
  fun `a response past the installed request timeout is a timeout`() {
    val dispatcher = StandardTestDispatcher()
    runTest(dispatcher) {
      val engine =
        MockEngine(
          MockEngineConfig().apply {
            this.dispatcher = dispatcher
            addHandler {
              delay(GEOCODING_TIMEOUT_MS + 1)
              respond("{}", HttpStatusCode.OK, jsonHeaders)
            }
          },
        )
      assertEquals(GeocodingOutcome.Timeout, KtorGeocodingClient(engine).search("Berlin", "en"))
    }
  }

  @Test
  fun `a response before the installed request timeout is not a timeout`() {
    val dispatcher = StandardTestDispatcher()
    runTest(dispatcher) {
      val engine =
        MockEngine(
          MockEngineConfig().apply {
            this.dispatcher = dispatcher
            addHandler {
              delay(GEOCODING_TIMEOUT_MS - 1)
              respond("{}", HttpStatusCode.OK, jsonHeaders)
            }
          },
        )
      assertEquals(GeocodingOutcome.Empty, KtorGeocodingClient(engine).search("Berlin", "en"))
    }
  }

  @Test
  fun `cancellation is rethrown`() {
    runBlocking {
      val engine = MockEngine { throw CancellationException("cancelled") }
      assertFailsWith<CancellationException> {
        KtorGeocodingClient(engine).search("Berlin", "en")
      }
    }
  }

  @Test
  fun `the request carries count ten and the UI language`() = runBlocking {
    val engine = MockEngine { respond("{}", HttpStatusCode.OK, jsonHeaders) }
    KtorGeocodingClient(engine).search("Berlin", "ru")

    assertEquals(
      "$GEOCODING_ENDPOINT?name=Berlin&count=10&language=ru",
      engine.requestHistory.single().url.toString(),
    )
  }
}
