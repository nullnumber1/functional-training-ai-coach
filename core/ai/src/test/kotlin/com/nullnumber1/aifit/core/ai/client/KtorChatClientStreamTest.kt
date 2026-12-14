package com.nullnumber1.aifit.core.ai.client

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.request.HttpRequestData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.close as closeWithCause
import io.ktor.utils.io.writeStringUtf8
import java.io.IOException
import java.net.SocketTimeoutException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val BASE_URL = "https://provider.example/v1/"
private const val API_KEY = "test-secret-key"
private val config = AiConfig(BASE_URL, "test-model", API_KEY)
private val schema = JsonObject(mapOf("type" to JsonPrimitive("object")))
private val messages = listOf(ChatMessage(ChatRole.USER, "user prompt"))
private val jsonHeaders =
  headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
private val sseHeaders = headersOf(HttpHeaders.ContentType, ContentType.Text.EventStream.toString())
private const val USAGE = """"usage":{"prompt_tokens":10,"completion_tokens":20}"""
private val successBody =
  """{"choices":[{"message":{"content":"plan"},"finish_reason":"stop"}],$USAGE}"""
private const val DONE = "data: [DONE]\n\n"

private fun clientWith(engine: MockEngine, waits: MutableList<Long> = mutableListOf()) =
  KtorChatClient(config, engine) { waits.add(it) }

private suspend fun wire(request: HttpRequestData): JsonObject =
  Json.parseToJsonElement(request.body.toByteArray().decodeToString()) as JsonObject

private fun frame(data: String, event: String? = null): String =
  (if (event == null) "" else "event: $event\n") + "data: $data\n\n"

private fun delta(text: String): String = frame("""{"choices":[{"delta":{"content":"$text"}}]}""")

private fun content(vararg parts: String): String = parts.joinToString("")

private fun engine(
  text: String,
  dispatcher: CoroutineDispatcher = Dispatchers.Default,
): MockEngine =
  MockEngine(
    MockEngineConfig().apply {
      this.dispatcher = dispatcher
      addHandler { respond(ByteReadChannel(text), HttpStatusCode.OK, sseHeaders) }
    },
  )

private fun sse(vararg parts: String, dispatcher: CoroutineDispatcher = Dispatchers.Default) =
  engine(content(*parts), dispatcher)

private val fullStream =
  arrayOf(
    ": keep-alive\n\n",
    frame("""{"choices":[{"delta":{}}]}"""),
    frame("""{"choices":[{"delta":{"role":"assistant"}}]}"""),
    delta("Hel"),
    delta("lo "),
    frame("""{"choices":[{"delta":{"content":"world"},"finish_reason":"stop"}]}"""),
    frame("""{"choices":[],$USAGE}"""),
    DONE,
  )

class KtorChatClientStreamTest {

  @Test
  fun `wire format carries stream flags schema and headers only where required`() = runTest {
    val streamEngine = sse(*fullStream, dispatcher = StandardTestDispatcher(testScheduler))
    assertTrue(
      clientWith(streamEngine).completeStream(messages, schema, "workout_plan", 100)
        is AiResult.Success,
    )
    val request = streamEngine.requestHistory.single()
    assertEquals(HttpMethod.Post, request.method)
    assertEquals("Bearer $API_KEY", request.headers[HttpHeaders.Authorization])
    assertEquals(ContentType.Text.EventStream.toString(), request.headers[HttpHeaders.Accept])
    val body = wire(request)
    assertEquals(JsonPrimitive(true), body["stream"])
    assertEquals(JsonPrimitive(true), (body["stream_options"] as JsonObject)["include_usage"])
    val format = body["response_format"] as JsonObject
    assertEquals(JsonPrimitive("json_schema"), format["type"])
    val spec = format["json_schema"] as JsonObject
    assertEquals(JsonPrimitive("workout_plan"), spec["name"])
    assertEquals(JsonPrimitive(true), spec["strict"])
    assertEquals(schema, spec["schema"])

    val textEngine = sse(*fullStream, dispatcher = StandardTestDispatcher(testScheduler))
    clientWith(textEngine).completeTextStream(messages, 100)
    val textBody = wire(textEngine.requestHistory.single())
    assertEquals(JsonPrimitive(true), textBody["stream"])
    assertEquals(JsonPrimitive(true), (textBody["stream_options"] as JsonObject)["include_usage"])
    assertFalse("response_format" in textBody)

    val plain = MockEngine { respond(successBody, HttpStatusCode.OK, jsonHeaders) }
    val client = clientWith(plain)
    client.complete(messages, schema, "workout_plan", 100)
    client.completeText(messages, 100)
    plain.requestHistory.forEach {
      val nonStream = wire(it)
      assertFalse("stream" in nonStream)
      assertFalse("stream_options" in nonStream)
    }
  }

  @Test
  fun `sse stream emits increasing deltas and returns full content usage and reason`() = runTest {
    val updates = mutableListOf<StreamUpdate>()
    val result =
      clientWith(sse(*fullStream, dispatcher = StandardTestDispatcher(testScheduler)))
        .completeStream(
          messages,
          schema,
          "workout_plan",
          100,
        ) {
          updates.add(it)
        }

    assertTrue(result is AiResult.Success, result.toString())
    assertEquals("Hello world", result.value.content)
    assertEquals(Usage(10, 20), result.value.usage)
    assertEquals("stop", result.value.finishReason)
    assertEquals(
      listOf<StreamUpdate>(
        StreamUpdate.Delta("Hel", 3),
        StreamUpdate.Delta("lo ", 6),
        StreamUpdate.Delta("world", 11),
      ),
      updates,
    )
  }

  @Test
  fun `usage on the finish chunk or a json body is accepted`() = runTest {
    val streamed =
      clientWith(
          sse(
            delta("done"),
            frame("""{"choices":[{"delta":{},"finish_reason":"stop"}],$USAGE}"""),
            DONE,
            dispatcher = StandardTestDispatcher(testScheduler),
          ),
        )
        .completeTextStream(messages, 100)
    assertTrue(streamed is AiResult.Success, streamed.toString())
    assertEquals("done", streamed.value.content)
    assertEquals(Usage(10, 20), streamed.value.usage)

    val updates = mutableListOf<StreamUpdate>()
    val plain = MockEngine { respond(successBody, HttpStatusCode.OK, jsonHeaders) }
    val direct =
      clientWith(plain).completeStream(messages, schema, "workout_plan", 100) { updates.add(it) }
    assertTrue(direct is AiResult.Success, direct.toString())
    assertEquals(listOf<StreamUpdate>(StreamUpdate.Delta("plan", 4)), updates)
  }

  @Test
  fun `permanent stream failures are not retried`() = runTest {
    val cases =
      listOf(
        content(frame("""{"choices":[{"delta":{"refusal":"cannot comply"}}]}"""), DONE) to
          AiError.Refused,
        content(
          frame("""{"choices":[{"delta":{"content":"plan"},"finish_reason":"content_filter"}]}"""),
          DONE,
        ) to AiError.Refused,
        content(
          frame("""{"choices":[{"delta":{"content":"plan"},"finish_reason":"refusal"}]}"""),
          DONE,
        ) to AiError.Refused,
        content(frame("""{"choices":[{"delta":{},"finish_reason":"length"}],$USAGE}"""), DONE) to
          AiError.Truncated,
        content(delta("plan"), DONE) to AiError.InvalidResponse("missing finish_reason"),
      )
    cases.forEach { (text, expected) ->
      val waits = mutableListOf<Long>()
      val streamEngine = engine(text, dispatcher = StandardTestDispatcher(testScheduler))
      val result =
        clientWith(streamEngine, waits).completeStream(messages, schema, "workout_plan", 100)
      assertEquals(expected, (result as AiResult.Failure).error, text)
      assertEquals(1, streamEngine.requestHistory.size, text)
      assertTrue(waits.isEmpty(), text)
    }
  }

  @Test
  fun `a complete answer without usage succeeds with unknown usage`() = runTest {
    val waits = mutableListOf<Long>()
    val streamEngine =
      engine(
        content(delta("plan"), frame("""{"choices":[{"delta":{},"finish_reason":"stop"}]}""")),
        dispatcher = StandardTestDispatcher(testScheduler),
      )
    val result =
      clientWith(streamEngine, waits).completeStream(messages, schema, "workout_plan", 100)

    assertTrue(result is AiResult.Success, result.toString())
    assertEquals("plan", result.value.content)
    assertNull(result.value.usage)
    assertEquals("stop", result.value.finishReason)
    assertEquals(1, streamEngine.requestHistory.size)
    assertTrue(waits.isEmpty())
  }

  @Test
  fun `a stream cut before the finish reason is a retryable network failure`() = runTest {
    val waits = mutableListOf<Long>()
    val streamEngine =
      engine(content(delta("partial")), dispatcher = StandardTestDispatcher(testScheduler))
    val result =
      clientWith(streamEngine, waits).completeStream(messages, schema, "workout_plan", 100)

    assertTrue((result as AiResult.Failure).error is AiError.Network, result.toString())
    assertEquals(3, streamEngine.requestHistory.size)
    assertEquals(listOf(1_000L, 2_000L), waits)
  }

  @Test
  fun `cut streams reset partial buffers and exhaust after two retries`() = runTest {
    var calls = 0
    val engine =
      MockEngine(
        MockEngineConfig().apply {
          dispatcher = StandardTestDispatcher(testScheduler)
          addHandler {
            calls++
            if (calls == 1) {
              respond(
                ByteReadChannel(content(delta("Hel"), delta("lo"))),
                HttpStatusCode.OK,
                sseHeaders,
              )
            } else {
              respond(ByteReadChannel(content(*fullStream)), HttpStatusCode.OK, sseHeaders)
            }
          }
        },
      )
    val waits = mutableListOf<Long>()
    val updates = mutableListOf<StreamUpdate>()
    val result =
      clientWith(engine, waits).completeStream(messages, schema, "workout_plan", 100) {
        updates.add(it)
      }

    assertTrue(result is AiResult.Success, result.toString())
    assertEquals("Hello world", result.value.content)
    assertEquals(
      listOf<StreamUpdate>(
        StreamUpdate.Delta("Hel", 3),
        StreamUpdate.Delta("lo", 5),
        StreamUpdate.Reset,
        StreamUpdate.Delta("Hel", 3),
        StreamUpdate.Delta("lo ", 6),
        StreamUpdate.Delta("world", 11),
      ),
      updates,
    )
    assertEquals(listOf(1_000L), waits)

    val stalled =
      sse(delta("partial"), delta("text"), dispatcher = StandardTestDispatcher(testScheduler))
    val stalledWaits = mutableListOf<Long>()
    val stalledUpdates = mutableListOf<StreamUpdate>()
    val failed =
      clientWith(stalled, stalledWaits).completeStream(messages, schema, "workout_plan", 100) {
        stalledUpdates.add(it)
      }
    assertTrue((failed as AiResult.Failure).error is AiError.Network)
    assertTrue(API_KEY !in failed.toString())
    assertEquals(3, stalled.requestHistory.size)
    assertEquals(listOf(1_000L, 2_000L), stalledWaits)
    assertEquals(2, stalledUpdates.count { it == StreamUpdate.Reset })
  }

  @Test
  fun `mid read failures either retry after reset or surface as timeout`() = runTest {
    val broken = ByteChannel()
    broken.writeStringUtf8(delta("partial"))
    broken.flush()
    var calls = 0
    val engine =
      MockEngine(
        MockEngineConfig().apply {
          dispatcher = StandardTestDispatcher(testScheduler)
          addHandler {
            calls++
            if (calls == 1) respond(broken, HttpStatusCode.OK, sseHeaders)
            else respond(ByteReadChannel(content(*fullStream)), HttpStatusCode.OK, sseHeaders)
          }
        },
      )
    var closed = false
    val updates = mutableListOf<StreamUpdate>()
    val result =
      clientWith(engine).completeStream(messages, schema, "workout_plan", 100) {
        updates.add(it)
        if (it is StreamUpdate.Delta && !closed) {
          closed = true
          broken.closeWithCause(IOException("reset, key=$API_KEY"))
        }
      }
    assertTrue(result is AiResult.Success, result.toString())
    assertEquals("Hello world", result.value.content)
    assertTrue(StreamUpdate.Reset in updates)
    assertEquals(2, engine.requestHistory.size)

    listOf<IOException>(
        SocketTimeoutException("slow read"),
        HttpRequestTimeoutException("slow read", 100L, null),
      )
      .forEach { cause ->
        val channel = ByteChannel()
        channel.writeStringUtf8(delta("partial"))
        channel.flush()
        val stalled =
          MockEngine(
            MockEngineConfig().apply {
              dispatcher = StandardTestDispatcher(testScheduler)
              addHandler { respond(channel, HttpStatusCode.OK, sseHeaders) }
            },
          )
        val waits = mutableListOf<Long>()
        var interrupted = false
        val failed =
          clientWith(stalled, waits).completeStream(messages, schema, "workout_plan", 100) {
            if (it is StreamUpdate.Delta && !interrupted) {
              interrupted = true
              channel.closeWithCause(cause)
            }
          }
        assertEquals(AiError.Timeout, (failed as AiResult.Failure).error)
        assertEquals(1, stalled.requestHistory.size, cause.toString())
        assertTrue(waits.isEmpty(), cause.toString())
      }
  }

  @Test
  fun `stream errors and http statuses are typed and scrubbed`() = runTest {
    val overloaded =
      sse(
        frame(
          """{"error":{"message":"overloaded key=$API_KEY","type":"overloaded_error"}}""",
          event = "error",
        ),
        dispatcher = StandardTestDispatcher(testScheduler),
      )
    val waits = mutableListOf<Long>()
    val eventResult =
      clientWith(overloaded, waits).completeStream(messages, schema, "workout_plan", 100)
    val eventError = (eventResult as AiResult.Failure).error
    assertTrue(eventError is AiError.Http)
    assertEquals(503, eventError.status)
    assertTrue(API_KEY !in eventError.body)
    assertTrue(API_KEY !in eventResult.toString())
    assertEquals(3, overloaded.requestHistory.size)
    assertEquals(listOf(1_000L, 2_000L), waits)

    listOf(
        HttpStatusCode.BadRequest to null,
        HttpStatusCode.Unauthorized to null,
        HttpStatusCode.TooManyRequests to "7",
        HttpStatusCode.InternalServerError to null,
      )
      .forEach { (status, retryAfter) ->
        val engine = MockEngine {
          respond(
            "key=$API_KEY " + "error ".repeat(100),
            status,
            headersOf(
              HttpHeaders.ContentType to listOf(ContentType.Application.Json.toString()),
              "Retry-After" to listOf(retryAfter ?: "1"),
            ),
          )
        }
        val result = clientWith(engine).completeStream(messages, schema, "workout_plan", 100)
        val error = (result as AiResult.Failure).error
        assertTrue(API_KEY !in result.toString(), status.toString())
        if (status == HttpStatusCode.TooManyRequests) {
          assertEquals(AiError.RateLimited(7), error)
        } else {
          assertTrue(error is AiError.Http, error.toString())
          assertEquals(status.value, error.status)
        }
      }
  }

  @Test
  fun `a stream that stalls after one event fails at the idle limit without retrying`() = runTest {
    val channel = ByteChannel()
    channel.writeStringUtf8(delta("partial"))
    channel.flush()
    val engine =
      MockEngine(
        MockEngineConfig().apply {
          dispatcher = StandardTestDispatcher(testScheduler)
          addHandler { respond(channel, HttpStatusCode.OK, sseHeaders) }
        },
      )
    val waits = mutableListOf<Long>()
    val updates = mutableListOf<StreamUpdate>()
    val startedAt = currentTime
    val result =
      clientWith(engine, waits).completeStream(messages, schema, "workout_plan", 100) {
        updates.add(it)
      }

    assertTrue(result is AiResult.Failure, result.toString())
    assertTrue(result.error is AiError.Network, result.toString())
    assertFalse(result.error.retryable)
    assertEquals(SSE_IDLE_TIMEOUT_MS, currentTime - startedAt)
    assertEquals(listOf<StreamUpdate>(StreamUpdate.Delta("partial", 7)), updates)
    assertEquals(1, engine.requestHistory.size)
    assertTrue(waits.isEmpty())
  }

  @Test
  fun `cancellation from a blocked stream propagates without retry`() = runTest {
    val open = ByteChannel()
    open.writeStringUtf8(delta("partial"))
    open.flush()
    val engine =
      MockEngine(
        MockEngineConfig().apply {
          dispatcher = StandardTestDispatcher(testScheduler)
          addHandler { respond(open, HttpStatusCode.OK, sseHeaders) }
        },
      )
    val client = clientWith(engine)
    val firstDelta = CompletableDeferred<Unit>()
    val job = async {
      client.completeStream(messages, schema, "workout_plan", 100) {
        if (it is StreamUpdate.Delta) firstDelta.complete(Unit)
      }
    }

    firstDelta.await()
    job.cancel()
    assertFailsWith<CancellationException> { job.await() }
    assertEquals(1, engine.requestHistory.size)
    client.close()
  }
}
