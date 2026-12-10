package com.nullnumber1.aifit.core.ai.client

import dev.zacsweers.metro.CloseableGraph
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.ExperimentalMetroApi
import dev.zacsweers.metro.OnGraphClose
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.createGraphFactory
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.HttpTimeoutCapability
import io.ktor.client.plugins.pluginOrNull
import io.ktor.client.request.HttpRequestData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.io.IOException
import java.net.SocketTimeoutException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val BASE_URL = "https://provider.example/v1/"
private const val API_KEY = "test-secret-key"
private val config = AiConfig(BASE_URL, "test-model", API_KEY)
private val schema: JsonObject =
  JsonObject(mapOf("type" to JsonPrimitive("object"), "properties" to JsonObject(emptyMap())))
private val dtoJson = Json
private val jsonHeaders =
  headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
private val messages =
  listOf(
    ChatMessage(ChatRole.SYSTEM, "system prompt"),
    ChatMessage(ChatRole.USER, "user prompt"),
    ChatMessage(ChatRole.ASSISTANT, "assistant prompt"),
  )
private val successBody =
  """
  {"choices":[{"message":{"role":"assistant","content":"plan"},"finish_reason":"stop"}],
   "usage":{"prompt_tokens":10,"completion_tokens":20}}
  """
    .trimIndent()

private fun engineResponding(vararg responses: Pair<HttpStatusCode, String>): MockEngine {
  var call = 0
  return MockEngine {
    val (status, body) = responses[call.coerceAtMost(responses.lastIndex)]
    call++
    respond(body, status, jsonHeaders)
  }
}

private fun engineFailing(times: Int, error: Throwable): MockEngine {
  var call = 0
  return MockEngine {
    call++
    if (call <= times) throw error
    respond(successBody, HttpStatusCode.OK, jsonHeaders)
  }
}

private fun engineRateLimited(vararg values: String): MockEngine {
  var call = 0
  return MockEngine {
    val value = values[call.coerceAtMost(values.lastIndex)]
    call++
    respond("slow down", HttpStatusCode.TooManyRequests, headersOf("Retry-After" to listOf(value)))
  }
}

private fun rateLimitedThenSuccess(retryAfter: String): MockEngine {
  var call = 0
  return MockEngine {
    call++
    if (call == 1) {
      respond(
        "slow down",
        HttpStatusCode.TooManyRequests,
        headersOf("Retry-After" to listOf(retryAfter)),
      )
    } else {
      respond(successBody, HttpStatusCode.OK, jsonHeaders)
    }
  }
}

private fun clientWith(engine: MockEngine, waits: MutableList<Long> = mutableListOf()) =
  KtorChatClient(config, engine) { waits.add(it) }

private class TrackingEngine(private val delegate: HttpClientEngine) :
  HttpClientEngine by delegate {
  var closed = false
    private set

  override fun close() {
    closed = true
    delegate.close()
  }
}

@OptIn(ExperimentalMetroApi::class)
@DependencyGraph(AiScope::class)
internal interface TestAiClientGraph : CloseableGraph {
  val chatClient: ChatClient

  @OnGraphClose
  fun closeClient(client: ChatClient) {
    client.close()
  }

  @DependencyGraph.Factory
  fun interface Factory {
    fun create(@Provides config: AiConfig, @Provides engine: HttpClientEngine): TestAiClientGraph
  }
}

class KtorChatClientTest {

  @Test
  fun `request carries model messages strict schema max tokens and bearer key`() = runTest {
    val engine = engineResponding(HttpStatusCode.OK to successBody)
    val result = clientWith(engine).complete(messages, schema, "workout_plan", 4096)

    assertTrue(result is AiResult.Success)
    val request: HttpRequestData = engine.requestHistory.single()
    assertEquals(HttpMethod.Post, request.method)
    assertEquals("https://provider.example/v1/chat/completions", request.url.toString())
    assertEquals("Bearer $API_KEY", request.headers[HttpHeaders.Authorization])
    assertEquals(ContentType.Application.Json, request.body.contentType?.withoutParameters())
    val sent =
      dtoJson.decodeFromString<ChatCompletionRequest>(request.body.toByteArray().decodeToString())
    assertEquals("test-model", sent.model)
    assertEquals(
      listOf(ChatRole.SYSTEM, ChatRole.USER, ChatRole.ASSISTANT),
      sent.messages.map { it.role },
    )
    assertEquals(
      listOf("system prompt", "user prompt", "assistant prompt"),
      sent.messages.map { it.content },
    )
    val format = checkNotNull(sent.responseFormat)
    assertEquals("json_schema", format.type)
    assertEquals("workout_plan", format.jsonSchema.name)
    assertTrue(format.jsonSchema.strict)
    assertEquals(schema, format.jsonSchema.schema)
    assertEquals(4096, sent.maxTokens)
  }

  @Test
  fun `wire body spells out response format type and strict`() = runTest {
    val engine = engineResponding(HttpStatusCode.OK to successBody)
    clientWith(engine).complete(messages, schema, "workout_plan", 4096)

    // Decoding into the DTO would fill the defaults back in; the raw JSON must carry them.
    val body =
      Json.parseToJsonElement(engine.requestHistory.single().body.toByteArray().decodeToString())
    val format = (body as JsonObject)["response_format"] as JsonObject
    assertEquals(JsonPrimitive("json_schema"), format["type"])
    assertEquals(JsonPrimitive(true), (format["json_schema"] as JsonObject)["strict"])
  }

  @Test
  fun `fallback wire body omits response format but keeps key headers model messages and tokens`() =
    runTest {
      val engine = engineResponding(HttpStatusCode.OK to successBody)
      val result = clientWith(engine).completeText(messages, 4096)

      assertTrue(result is AiResult.Success)
      val request = engine.requestHistory.single()
      assertEquals(HttpMethod.Post, request.method)
      assertEquals("https://provider.example/v1/chat/completions", request.url.toString())
      assertEquals("Bearer $API_KEY", request.headers[HttpHeaders.Authorization])
      assertEquals(ContentType.Application.Json, request.body.contentType?.withoutParameters())
      val body = Json.parseToJsonElement(request.body.toByteArray().decodeToString()) as JsonObject
      assertFalse("response_format" in body, body.toString())
      assertEquals(JsonPrimitive("test-model"), body["model"])
      assertEquals(JsonPrimitive(4096), body["max_tokens"])
      val sent =
        dtoJson.decodeFromString<ChatCompletionRequest>(
          request.body.toByteArray().decodeToString(),
        )
      assertEquals(messages, sent.messages)
    }

  @Test
  fun `parses content usage and finish reason`() = runTest {
    val result =
      clientWith(engineResponding(HttpStatusCode.OK to successBody))
        .complete(messages, schema, "workout_plan", 100)

    assertTrue(result is AiResult.Success)
    assertEquals("plan", result.value.content)
    assertEquals(10, checkNotNull(result.value.usage).promptTokens)
    assertEquals(20, checkNotNull(result.value.usage).completionTokens)
    assertEquals("stop", result.value.finishReason)
  }

  @Test
  fun `http error carries truncated scrubbed body`() = runTest {
    val body = "key=$API_KEY " + "error ".repeat(100)
    val result =
      clientWith(engineResponding(HttpStatusCode.InternalServerError to body))
        .complete(messages, schema, "workout_plan", 100)

    assertTrue(result is AiResult.Failure)
    val error = result.error
    assertTrue(error is AiError.Http)
    assertEquals(500, error.status)
    // The fragment is the response body itself, not a Ktor exception message with method and URL.
    assertEquals(("key=*** " + "error ".repeat(100)).take(500), error.body)
    assertTrue(API_KEY !in error.body)
    assertTrue(API_KEY !in result.toString())
  }

  @Test
  fun `http error keeps model name dates and request id intact`() = runTest {
    val body =
      "The model `gpt-4o-mini` does not exist; request 123e4567-e89b-12d3-a456-426614174000 at 2026-12-06"
    val result =
      clientWith(engineResponding(HttpStatusCode.BadRequest to body))
        .complete(messages, schema, "workout_plan", 100)

    assertTrue(result is AiResult.Failure)
    val error = result.error
    assertTrue(error is AiError.Http)
    assertEquals(body, error.body)
  }

  @Test
  fun `rate limited carries retry after`() = runTest {
    val engine = MockEngine {
      respond(
        "slow down",
        HttpStatusCode.TooManyRequests,
        headersOf(
          "Retry-After" to listOf("30"),
          HttpHeaders.ContentType to listOf(ContentType.Application.Json.toString()),
        ),
      )
    }
    val result = clientWith(engine).complete(messages, schema, "workout_plan", 100)

    assertTrue(result is AiResult.Failure)
    assertEquals(AiError.RateLimited(30), result.error)
  }

  @Test
  fun `network failure is typed and scrubbed`() = runTest {
    val result =
      clientWith(engineFailing(3, IOException("offline, key=$API_KEY")))
        .complete(messages, schema, "workout_plan", 100)

    assertTrue(result is AiResult.Failure)
    val error = result.error
    assertTrue(error is AiError.Network)
    assertTrue(API_KEY !in error.detail)
  }

  @Test
  fun `timeout failure is typed`() = runTest {
    val result =
      clientWith(engineFailing(3, HttpRequestTimeoutException("slow", 100L, null)))
        .complete(messages, schema, "workout_plan", 100)

    assertEquals(AiError.Timeout, (result as AiResult.Failure).error)
  }

  @Test
  fun `socket timeout is typed and not retried`() = runTest {
    // Count calls here: MockEngine records requestHistory only for handlers that return a response.
    var calls = 0
    val engine = MockEngine {
      calls++
      throw SocketTimeoutException("slow read")
    }
    val waits = mutableListOf<Long>()
    val result = clientWith(engine, waits).complete(messages, schema, "workout_plan", 100)

    assertEquals(AiError.Timeout, (result as AiResult.Failure).error)
    assertEquals(1, calls)
    assertEquals(listOf<Long>(), waits)
  }

  @Test
  fun `connect timeout is retried as a network failure`() = runTest {
    var calls = 0
    val engine = MockEngine {
      calls++
      if (calls <= 2) throw ConnectTimeoutException("no route", null)
      respond(successBody, HttpStatusCode.OK, jsonHeaders)
    }
    val waits = mutableListOf<Long>()
    val result = clientWith(engine, waits).complete(messages, schema, "workout_plan", 100)

    assertTrue(result is AiResult.Success, result.toString())
    assertEquals(3, calls)
    assertEquals(listOf(1_000L, 2_000L), waits)
  }

  @Test
  fun `connect timeout with a socket cause is retried as a network failure`() = runTest {
    // OkHttp wraps its connect timeout as ConnectTimeoutException(cause = SocketTimeoutException).
    // The socket cause must not turn the connect failure into a non-retryable read timeout.
    var calls = 0
    val engine = MockEngine {
      calls++
      if (calls <= 2) {
        throw ConnectTimeoutException("no route", SocketTimeoutException("connect timed out"))
      }
      respond(successBody, HttpStatusCode.OK, jsonHeaders)
    }
    val waits = mutableListOf<Long>()
    val result = clientWith(engine, waits).complete(messages, schema, "workout_plan", 100)

    assertTrue(result is AiResult.Success, result.toString())
    assertEquals(3, calls)
    assertEquals(listOf(1_000L, 2_000L), waits)
  }

  @Test
  fun `malformed response is invalid response`() = runTest {
    val result =
      clientWith(engineResponding(HttpStatusCode.OK to "not json"))
        .complete(messages, schema, "workout_plan", 100)

    assertTrue((result as AiResult.Failure).error is AiError.InvalidResponse)
  }

  @Test
  fun `missing fields are invalid response`() = runTest {
    val bodies =
      listOf(
        """{"choices":[],"usage":{"prompt_tokens":1,"completion_tokens":2}}""",
        """{"choices":[{"message":{"content":"plan"},"finish_reason":"stop"}]}""",
        """
        |{"choices":[{"message":{"content":""},"finish_reason":"stop"}],
        |"usage":{"prompt_tokens":1,"completion_tokens":2}}
        """
          .trimMargin(),
      )
    bodies.forEach { body ->
      val result =
        clientWith(engineResponding(HttpStatusCode.OK to body))
          .complete(messages, schema, "workout_plan", 100)
      assertTrue((result as AiResult.Failure).error is AiError.InvalidResponse, body)
    }
  }

  @Test
  fun `refusal and truncation are detected from finish reason`() = runTest {
    val refusal =
      """
      |{"choices":[{"message":{"content":"plan","refusal":"no"},"finish_reason":"stop"}],
      |"usage":{"prompt_tokens":1,"completion_tokens":2}}
      """
        .trimMargin()
    val filtered =
      """
      |{"choices":[{"message":{"content":"plan"},"finish_reason":"content_filter"}],
      |"usage":{"prompt_tokens":1,"completion_tokens":2}}
      """
        .trimMargin()
    val truncated =
      """
      |{"choices":[{"message":{"content":"partial"},"finish_reason":"length"}],
      |"usage":{"prompt_tokens":1,"completion_tokens":2}}
      """
        .trimMargin()
    listOf(refusal to AiError.Refused, filtered to AiError.Refused, truncated to AiError.Truncated)
      .forEach { (body, expected) ->
        val result =
          clientWith(engineResponding(HttpStatusCode.OK to body))
            .complete(messages, schema, "workout_plan", 100)
        assertEquals(expected, (result as AiResult.Failure).error)
      }
  }

  @Test
  fun `retries transient failures with exponential waits`() = runTest {
    val cases =
      listOf(
        engineFailing(1, IOException("offline")),
        engineResponding(
          HttpStatusCode.TooManyRequests to "wait",
          HttpStatusCode.OK to successBody,
        ),
        engineResponding(
          HttpStatusCode.ServiceUnavailable to "busy",
          HttpStatusCode.OK to successBody,
        ),
      )
    cases.forEachIndexed { index, engine ->
      val waits = mutableListOf<Long>()
      val result = clientWith(engine, waits).complete(messages, schema, "workout_plan", 100)
      assertTrue(result is AiResult.Success, "case $index")
      assertEquals(listOf(1_000L), waits, "case $index")
    }
  }

  @Test
  fun `rate limited waits the advertised retry after`() = runTest {
    val waits = mutableListOf<Long>()
    val result =
      clientWith(rateLimitedThenSuccess("7"), waits).complete(messages, schema, "workout_plan", 100)

    assertTrue(result is AiResult.Success)
    assertEquals(listOf(7_000L), waits)
  }

  @Test
  fun `retry after is capped and applied on every attempt`() = runTest {
    val waits = mutableListOf<Long>()
    val engine = engineRateLimited("120", "3600")
    val result = clientWith(engine, waits).complete(messages, schema, "workout_plan", 100)

    assertTrue((result as AiResult.Failure).error is AiError.RateLimited)
    assertEquals(3, engine.requestHistory.size)
    assertEquals(listOf(30_000L, 30_000L), waits)
  }

  @Test
  fun `invalid retry after falls back to backoff`() = runTest {
    val waits = mutableListOf<Long>()
    val result =
      clientWith(engineRateLimited("nonsense"), waits)
        .complete(messages, schema, "workout_plan", 100)

    assertEquals(AiError.RateLimited(null), (result as AiResult.Failure).error)
    assertEquals(listOf(1_000L, 2_000L), waits)
  }

  @Test
  fun `stops after two retries`() = runTest {
    val engine = engineResponding(HttpStatusCode.InternalServerError to "busy")
    val waits = mutableListOf<Long>()
    val result = clientWith(engine, waits).complete(messages, schema, "workout_plan", 100)

    assertTrue((result as AiResult.Failure).error is AiError.Http)
    assertEquals(3, engine.requestHistory.size)
    assertEquals(listOf(1_000L, 2_000L), waits)
  }

  @Test
  fun `does not retry permanent failures`() = runTest {
    val badRequest = engineResponding(HttpStatusCode.BadRequest to "bad request")
    val waits = mutableListOf<Long>()
    val requestError = clientWith(badRequest, waits).complete(messages, schema, "workout_plan", 100)
    assertEquals(AiError.Http(400, "bad request"), (requestError as AiResult.Failure).error)
    assertEquals(listOf<Long>(), waits)
    assertEquals(1, badRequest.requestHistory.size)

    val malformed = engineResponding(HttpStatusCode.OK to "not json")
    val parseError = clientWith(malformed, waits).complete(messages, schema, "workout_plan", 100)
    assertTrue((parseError as AiResult.Failure).error is AiError.InvalidResponse)
    assertEquals(listOf<Long>(), waits)
    assertEquals(1, malformed.requestHistory.size)
  }

  @Test
  fun `config string masks the key`() {
    assertTrue(API_KEY !in config.toString())
    assertTrue(MASKED_API_KEY in config.toString())
  }

  @Test
  fun `client error detail scrubs the configured key and truncates`() {
    val client = clientWith(MockEngine { respond(successBody, HttpStatusCode.OK, jsonHeaders) })
    val text = "key=$API_KEY " + "error ".repeat(100)

    val detail = client.errorDetail(text)

    assertEquals(("key=*** " + "error ".repeat(100)).take(500), detail)
    assertTrue(API_KEY !in detail)
  }

  @Test
  fun `default client error detail truncates without scrubbing`() {
    val client =
      object : ChatClient {
        override suspend fun complete(
          messages: List<ChatMessage>,
          schema: JsonObject,
          schemaName: String,
          maxTokens: Int,
        ): AiResult<ChatCompletion> = error("not used")

        override fun close() = Unit
      }
    val text = "key=$API_KEY " + "error ".repeat(100)

    val detail = client.errorDetail(text)

    assertEquals(text.take(500), detail)
    assertTrue(API_KEY in detail)
  }

  @Test
  fun `cancellation in the call is propagated`() = runTest {
    val engine = MockEngine { throw CancellationException("cancelled by caller") }

    assertFailsWith<CancellationException> {
      clientWith(engine).complete(messages, schema, "workout_plan", 100)
    }
  }

  @Test
  fun `cancellation during backoff is propagated`() = runTest {
    val engine = engineResponding(HttpStatusCode.InternalServerError to "busy")
    val client = KtorChatClient(config, engine) { throw CancellationException("cancelled in wait") }

    assertFailsWith<CancellationException> {
      client.complete(messages, schema, "workout_plan", 100)
    }
  }

  @Test
  fun `timeouts are configured`() {
    val client = clientWith(MockEngine { respond(successBody, HttpStatusCode.OK, jsonHeaders) })
    // Ktor 3.6 does not expose HttpTimeoutConfig through the installed plugin, so assert both
    // that the plugin is installed and that the config passed to it has the required values.
    assertTrue(client.httpClient.pluginOrNull(HttpTimeout) != null)
    assertEquals(CONNECT_TIMEOUT_MS, client.timeoutConfig.connectTimeoutMillis)
    assertEquals(REQUEST_TIMEOUT_MS, client.timeoutConfig.requestTimeoutMillis)
    assertEquals(SOCKET_TIMEOUT_MS, client.timeoutConfig.socketTimeoutMillis)
  }

  @Test
  fun `a response after ten seconds succeeds with virtual time`() = runTest {
    // MockEngine must use the test dispatcher, otherwise delay(11_000) uses real time and
    // advanceTimeBy cannot drive it. The old OkHttp read timeout was 10 s, so a non-streaming
    // answer that needs longer must still succeed with the raised socket timeout.
    var appliedSocketTimeout: Long? = null
    val engine =
      MockEngine(
        MockEngineConfig().apply {
          dispatcher = StandardTestDispatcher(testScheduler)
          addHandler { request ->
            appliedSocketTimeout =
              request.getCapabilityOrNull(HttpTimeoutCapability)?.socketTimeoutMillis
            delay(11_000)
            respond(successBody, HttpStatusCode.OK, jsonHeaders)
          }
        },
      )
    val call = async { clientWith(engine).complete(messages, schema, "workout_plan", 100) }

    advanceTimeBy(10_000)
    assertFalse(call.isCompleted)
    advanceTimeBy(1_000)
    advanceUntilIdle()

    val result = call.await()
    assertTrue(result is AiResult.Success, result.toString())
    assertEquals(1, engine.requestHistory.size)
    val socketTimeout =
      checkNotNull(appliedSocketTimeout) { "HttpTimeout capability is missing from the request" }
    assertEquals(SOCKET_TIMEOUT_MS, socketTimeout)
    assertTrue(socketTimeout > 10_000L)
  }

  @Test
  fun `graph shares one client and closes it with the scope`() {
    val engine = TrackingEngine(MockEngine { respond(successBody, HttpStatusCode.OK, jsonHeaders) })
    val graph = createGraphFactory<TestAiClientGraph.Factory>().create(config, engine)

    try {
      val client = graph.chatClient
      assertTrue(client is KtorChatClient)
      assertSame(client, graph.chatClient)
      assertEquals(false, engine.closed)
    } finally {
      graph.close()
    }

    assertEquals(true, engine.closed)
  }
}
