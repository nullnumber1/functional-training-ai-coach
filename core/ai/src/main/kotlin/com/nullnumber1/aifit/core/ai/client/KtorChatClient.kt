package com.nullnumber1.aifit.core.ai.client

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

internal const val CONNECT_TIMEOUT_MS: Long = 10_000
internal const val REQUEST_TIMEOUT_MS: Long = 180_000

// Non-streaming generation sends no byte until the whole answer is ready; OkHttp defaults to 10 s.
internal const val SOCKET_TIMEOUT_MS: Long = REQUEST_TIMEOUT_MS

private const val ENDPOINT_PATH = "/chat/completions"
private const val MAX_RETRIES = 2
private const val BASE_RETRY_DELAY_MS = 1_000L
private const val MILLIS_PER_SECOND = 1_000L
// A hostile provider must not stall the caller beyond the request timeout with Retry-After.
private const val MAX_RETRY_AFTER_MS = 30_000L
private val SERVER_ERROR_STATUSES = 500..599
/**
 * Defaults are encoded: `response_format.type` and `json_schema.strict` are defaults in the DTOs,
 * and Anthropic's OpenAI-compatible endpoint rejects a request without `strict` (400). Nulls are
 * omitted so the fallback's absent `response_format` is not sent as `"response_format": null`,
 * which providers that reject JSON Schema also refuse.
 */
private val payloadJson = Json {
  ignoreUnknownKeys = true
  encodeDefaults = true
  explicitNulls = false
}

/** OpenAI-compatible `/chat/completions` client. All failures are returned as [AiError]. */
class KtorChatClient(
  config: AiConfig,
  engine: HttpClientEngine,
  private val wait: suspend (Long) -> Unit = { delay(it) },
) : ChatClient {
  private val ownedEngine: HttpClientEngine = engine
  private val apiKey = config.apiKey
  private val model = config.model
  private val endpoint = config.baseUrl.trimEnd('/') + ENDPOINT_PATH
  private val authorization = "Bearer $apiKey"

  internal val timeoutConfig =
    HttpTimeoutConfig().apply {
      connectTimeoutMillis = CONNECT_TIMEOUT_MS
      requestTimeoutMillis = REQUEST_TIMEOUT_MS
      socketTimeoutMillis = SOCKET_TIMEOUT_MS
    }

  internal val httpClient: HttpClient =
    HttpClient(engine) {
      install(ContentNegotiation) { json(payloadJson) }
      install(HttpTimeout) {
        connectTimeoutMillis = timeoutConfig.connectTimeoutMillis
        requestTimeoutMillis = timeoutConfig.requestTimeoutMillis
        socketTimeoutMillis = timeoutConfig.socketTimeoutMillis
      }
    }

  override suspend fun complete(
    messages: List<ChatMessage>,
    schema: JsonObject,
    schemaName: String,
    maxTokens: Int,
  ): AiResult<ChatCompletion> =
    sendWithRetries(
      ChatCompletionRequest(
        model = model,
        messages = messages,
        responseFormat =
          ResponseFormat(jsonSchema = JsonSchemaSpec(name = schemaName, schema = schema)),
        maxTokens = maxTokens,
      ),
    )

  /** Same endpoint, key and retries as [complete], but the wire body has no `response_format`. */
  override suspend fun completeText(
    messages: List<ChatMessage>,
    maxTokens: Int,
  ): AiResult<ChatCompletion> =
    sendWithRetries(
      ChatCompletionRequest(
        model = model,
        messages = messages,
        responseFormat = null,
        maxTokens = maxTokens,
      ),
    )

  override suspend fun completeStream(
    messages: List<ChatMessage>,
    schema: JsonObject,
    schemaName: String,
    maxTokens: Int,
    onUpdate: suspend (StreamUpdate) -> Unit,
  ): AiResult<ChatCompletion> =
    sendStreamWithRetries(
      ChatCompletionRequest(
        model = model,
        messages = messages,
        responseFormat =
          ResponseFormat(jsonSchema = JsonSchemaSpec(name = schemaName, schema = schema)),
        maxTokens = maxTokens,
        stream = true,
        streamOptions = StreamOptions(includeUsage = true),
      ),
      onUpdate,
    )

  /** Streamed [completeText]: the wire body has no `response_format`. */
  override suspend fun completeTextStream(
    messages: List<ChatMessage>,
    maxTokens: Int,
    onUpdate: suspend (StreamUpdate) -> Unit,
  ): AiResult<ChatCompletion> =
    sendStreamWithRetries(
      ChatCompletionRequest(
        model = model,
        messages = messages,
        responseFormat = null,
        maxTokens = maxTokens,
        stream = true,
        streamOptions = StreamOptions(includeUsage = true),
      ),
      onUpdate,
    )

  private suspend fun sendWithRetries(body: ChatCompletionRequest): AiResult<ChatCompletion> {
    var retry = 0
    while (true) {
      when (val result = send(body)) {
        is AiResult.Success -> return result
        is AiResult.Failure -> {
          if (!result.error.isRetryable() || retry >= MAX_RETRIES) return result
          retry++
          wait(retryDelay(result.error, retry))
        }
      }
    }
  }

  private suspend fun sendStreamWithRetries(
    body: ChatCompletionRequest,
    onUpdate: suspend (StreamUpdate) -> Unit,
  ): AiResult<ChatCompletion> {
    var retry = 0
    while (true) {
      when (val result = sendStream(body, onUpdate)) {
        is AiResult.Success -> return result
        is AiResult.Failure -> {
          if (!result.error.isRetryable() || retry >= MAX_RETRIES) return result
          retry++
          // A retried stream starts from an empty buffer; downstream must drop partial deltas.
          onUpdate(StreamUpdate.Reset)
          wait(retryDelay(result.error, retry))
        }
      }
    }
  }

  override fun close() {
    httpClient.close()
    // Ktor does not manage an engine passed to HttpClient(engine): its owner must close it.
    ownedEngine.close()
  }

  /** Retry-After takes precedence for 429; other retryable failures use exponential backoff. */
  private fun retryDelay(error: AiError, retry: Int): Long {
    val backoff = BASE_RETRY_DELAY_MS shl (retry - 1)
    val seconds = (error as? AiError.RateLimited)?.retryAfterSeconds?.takeIf { it >= 0 }
    return if (seconds == null) backoff
    else
      (seconds.coerceAtMost(MAX_RETRY_AFTER_MS / MILLIS_PER_SECOND) * MILLIS_PER_SECOND)
        .coerceAtMost(MAX_RETRY_AFTER_MS)
  }

  private suspend fun send(body: ChatCompletionRequest): AiResult<ChatCompletion> =
    try {
      val response =
        httpClient.post(endpoint) {
          header(HttpHeaders.Authorization, authorization)
          contentType(ContentType.Application.Json)
          setBody(body)
        }
      if (response.status.isSuccess()) {
        parse(response.bodyAsText())
      } else {
        AiResult.Failure(responseError(response))
      }
    } catch (e: CancellationException) {
      // Cancellation is control flow, not a provider failure: the caller must see it.
      throw e
    } catch (e: ResponseException) {
      AiResult.Failure(responseError(e.response, e.message.orEmpty()))
    } catch (e: IOException) {
      if (e.isTimeout()) AiResult.Failure(AiError.Timeout)
      else AiResult.Failure(AiError.Network(detail(e)))
    } catch (
      // Failure boundary: an unexpected runtime failure must still become a typed AiError.
      @Suppress("TooGenericExceptionCaught") e: Exception,) {
      AiResult.Failure(AiError.Network(detail(e)))
    }

  /** Unlike [send], success is read from an event stream; failures share the same retry policy. */
  private suspend fun sendStream(
    body: ChatCompletionRequest,
    onUpdate: suspend (StreamUpdate) -> Unit,
  ): AiResult<ChatCompletion> =
    try {
      httpClient
        .preparePost(endpoint) {
          header(HttpHeaders.Authorization, authorization)
          header(HttpHeaders.Accept, ContentType.Text.EventStream.toString())
          contentType(ContentType.Application.Json)
          setBody(body)
        }
        .execute { response ->
          when {
            !response.status.isSuccess() -> AiResult.Failure(responseError(response))
            response.contentType()?.withoutParameters() == ContentType.Application.Json -> {
              val result = parse(response.bodyAsText())
              if (result is AiResult.Success) {
                onUpdate(StreamUpdate.Delta(result.value.content, result.value.content.length))
              }
              result
            }
            else -> readSseCompletion(response.bodyAsChannel(), ::errorDetail, onUpdate)
          }
        }
    } catch (e: CancellationException) {
      // Cancellation is control flow, not a provider failure: the caller must see it.
      throw e
    } catch (e: ResponseException) {
      AiResult.Failure(responseError(e.response, e.message.orEmpty()))
    } catch (e: IOException) {
      if (e.isTimeout()) AiResult.Failure(AiError.Timeout)
      else AiResult.Failure(AiError.Network(detail(e)))
    } catch (
      // Failure boundary: an unexpected runtime failure must still become a typed AiError.
      @Suppress("TooGenericExceptionCaught") e: Exception,) {
      AiResult.Failure(AiError.Network(detail(e)))
    }

  /** Scrubs the exact key this client sends with every request. */
  override fun errorDetail(text: String): String = scrubAndTruncate(text, apiKey)

  private suspend fun responseError(response: HttpResponse, fallbackBody: String? = null): AiError {
    val status = response.status.value
    if (status == HttpStatusCode.TooManyRequests.value) {
      return AiError.RateLimited(response.headers["Retry-After"]?.trim()?.toLongOrNull())
    }
    val body = response.bodyAsText().ifBlank { fallbackBody.orEmpty() }
    return AiError.Http(status, errorDetail(body))
  }

  private fun parse(text: String): AiResult<ChatCompletion> =
    try {
      toResult(payloadJson.decodeFromString<ChatCompletionResponse>(text))
    } catch (e: SerializationException) {
      invalid(e.message.orEmpty())
    }

  private fun toResult(payload: ChatCompletionResponse): AiResult<ChatCompletion> {
    val choice = payload.choices.firstOrNull()
    val content = choice?.message?.content
    val finishReason = choice?.finishReason
    return when {
      choice == null -> invalid("no choices in response")
      !choice.message.refusal.isNullOrBlank() -> AiResult.Failure(AiError.Refused)
      finishReason == null -> invalid("missing finish_reason")
      finishReason == "length" -> AiResult.Failure(AiError.Truncated)
      finishReason == "content_filter" -> AiResult.Failure(AiError.Refused)
      finishReason != "stop" -> invalid("unknown finish_reason: $finishReason")
      content.isNullOrBlank() -> invalid("empty message content")
      payload.usage == null -> invalid("missing usage")
      else -> AiResult.Success(ChatCompletion(content, payload.usage, finishReason))
    }
  }

  private fun invalid(reason: String): AiResult<Nothing> =
    AiResult.Failure(invalidResponse(reason, this))

  /** Timeouts and idle stalls are not retried: the answer was already awaited too long. */
  private fun AiError.isRetryable(): Boolean =
    (this is AiError.Network && retryable) ||
      this is AiError.RateLimited ||
      (this is AiError.Http && status in SERVER_ERROR_STATUSES)

  // Channel reads can wrap the original timeout in another IOException; inspect the whole chain.
  // A connect timeout carries a SocketTimeoutException cause but is not a read timeout: stop there
  // so it stays a retryable Network failure; ConnectTimeoutException is a ConnectException.
  private fun Throwable.isTimeout(): Boolean =
    generateSequence(this) { current -> current.cause?.takeIf { it !== current } }
      .takeWhile { it !is ConnectException }
      .any { it is HttpRequestTimeoutException || it is SocketTimeoutException }

  private fun detail(value: Throwable): String =
    errorDetail(value.message?.takeIf { it.isNotBlank() } ?: value::class.simpleName.orEmpty())
}
