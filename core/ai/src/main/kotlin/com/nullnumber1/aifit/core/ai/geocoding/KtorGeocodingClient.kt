package com.nullnumber1.aifit.core.ai.geocoding

import com.nullnumber1.aifit.core.model.GeoPoint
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
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

internal const val GEOCODING_ENDPOINT = "https://geocoding-api.open-meteo.com/v1/search"
internal const val GEOCODING_COUNT = 10
internal const val GEOCODING_TIMEOUT_MS = 5_000L

private val wireJson = Json { ignoreUnknownKeys = true }

@Serializable private data class GeocodingResponse(val results: List<GeocodingDto>? = null)

@Serializable
private data class GeocodingDto(
  val name: String,
  val latitude: Double?,
  val longitude: Double?,
  @SerialName("admin1") val region: String? = null,
  val country: String? = null,
)

/** Ktor client for the keyless Open-Meteo geocoding API; tests supply a `MockEngine`. */
class KtorGeocodingClient(engine: HttpClientEngine) : GeocodingClient {
  internal val timeoutConfig =
    HttpTimeoutConfig().apply {
      connectTimeoutMillis = GEOCODING_TIMEOUT_MS
      requestTimeoutMillis = GEOCODING_TIMEOUT_MS
      socketTimeoutMillis = GEOCODING_TIMEOUT_MS
    }

  private val client =
    HttpClient(engine) {
      install(HttpTimeout) {
        connectTimeoutMillis = timeoutConfig.connectTimeoutMillis
        requestTimeoutMillis = timeoutConfig.requestTimeoutMillis
        socketTimeoutMillis = timeoutConfig.socketTimeoutMillis
      }
    }

  override suspend fun search(query: String, language: String): GeocodingOutcome =
    try {
      val response =
        client.get(GEOCODING_ENDPOINT) {
          parameter("name", query.trim())
          parameter("count", GEOCODING_COUNT)
          parameter("language", language)
        }
      if (!response.status.isSuccess()) {
        GeocodingOutcome.Failed
      } else {
        val payload = wireJson.decodeFromString<GeocodingResponse>(response.bodyAsText())
        val matches =
          payload.results.orEmpty().mapNotNull { item ->
            val lat = item.latitude ?: return@mapNotNull null
            val lon = item.longitude ?: return@mapNotNull null
            GeocodingMatch(item.name, item.region, item.country, GeoPoint(lat, lon))
          }
        if (matches.isEmpty()) GeocodingOutcome.Empty else GeocodingOutcome.Found(matches)
      }
    } catch (cancellation: CancellationException) {
      throw cancellation
    } catch (_: HttpRequestTimeoutException) {
      GeocodingOutcome.Timeout
    } catch (_: SocketTimeoutException) {
      GeocodingOutcome.Timeout
    } catch (_: SerializationException) {
      GeocodingOutcome.Failed
    } catch (_: IOException) {
      GeocodingOutcome.Failed
    } catch (
      // Failure boundary: an unexpected transport issue must still produce an explicit state.
      @Suppress("TooGenericExceptionCaught") _: Exception,) {
      GeocodingOutcome.Failed
    }
}
