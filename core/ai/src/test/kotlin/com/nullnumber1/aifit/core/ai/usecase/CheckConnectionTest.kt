package com.nullnumber1.aifit.core.ai.usecase

import com.nullnumber1.aifit.core.ai.client.AiError
import com.nullnumber1.aifit.core.ai.client.AiResult
import com.nullnumber1.aifit.core.ai.client.ChatClient
import com.nullnumber1.aifit.core.ai.client.ChatCompletion
import com.nullnumber1.aifit.core.ai.client.ChatMessage
import com.nullnumber1.aifit.core.ai.client.ChatRole
import com.nullnumber1.aifit.core.ai.client.MASKED_API_KEY
import com.nullnumber1.aifit.core.ai.client.Usage
import com.nullnumber1.aifit.core.ai.client.scrubAndTruncate
import com.nullnumber1.aifit.core.ai.structured.SCHEMA_IN_PROMPT
import com.nullnumber1.aifit.core.ai.structured.SchemaSupportCache
import com.nullnumber1.aifit.core.model.JsonSchema
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

private const val SYSTEM_PROMPT = """Reply with {"ok": true}."""
private const val USER_PROMPT = "ping"
private const val API_KEY = "test-secret-key"
private val strictJson = Json { ignoreUnknownKeys = false }

private data class Call(
  val messages: List<ChatMessage>,
  val schema: JsonObject,
  val schemaName: String,
  val maxTokens: Int,
  val withResponseFormat: Boolean = true,
)

private class FakeChatClient(
  vararg answers: AiResult<ChatCompletion>,
  private val secret: String = API_KEY,
) : ChatClient {
  val calls = mutableListOf<Call>()
  var errorDetailCalls = 0
    private set

  private val queued = answers.toMutableList()

  override suspend fun complete(
    messages: List<ChatMessage>,
    schema: JsonObject,
    schemaName: String,
    maxTokens: Int,
  ): AiResult<ChatCompletion> {
    check(queued.isNotEmpty()) { "unexpected extra client call" }
    record(Call(messages, schema, schemaName, maxTokens))
    return queued.removeAt(0)
  }

  override suspend fun completeText(
    messages: List<ChatMessage>,
    maxTokens: Int,
  ): AiResult<ChatCompletion> {
    record(Call(messages, JsonObject(emptyMap()), "text", maxTokens, false))
    return queued.removeAt(0)
  }

  private fun record(call: Call) {
    check(queued.isNotEmpty()) { "unexpected extra client call" }
    calls += call
  }

  override fun errorDetail(text: String): String {
    errorDetailCalls++
    return scrubAndTruncate(text, secret)
  }

  // This double owns no resources; real clients release their engine here.
  override fun close() = Unit
}

private fun answer(content: String) = AiResult.Success(ChatCompletion(content, Usage(1, 1), "stop"))

class CheckConnectionTest {

  @Test
  fun `valid ping reply succeeds`() = runTest {
    val client = FakeChatClient(answer("""{"ok": true}"""))

    assertEquals(ConnectionResult.Ok, CheckConnection().check(client))
    assertEquals(1, client.calls.size)
  }

  @Test
  fun `ok value does not affect the result`() = runTest {
    val client = FakeChatClient(answer("""{"ok": false}"""))

    assertEquals(ConnectionResult.Ok, CheckConnection().check(client))
  }

  @Test
  fun `malformed reply is an invalid response with a reason`() = runTest {
    val client = FakeChatClient(answer("not json"))

    val result = CheckConnection().check(client)

    assertTrue(result is ConnectionResult.Failed)
    val error = result.error
    assertTrue(error is AiError.InvalidResponse)
    assertTrue("invalid ping JSON" in error.detail, error.detail)
    assertEquals(1, client.calls.size)
  }

  @Test
  fun `unlabelled key in a malformed reply is masked and truncated`() = runTest {
    val broken = """{"ok": "$API_KEY ${"x".repeat(700)}"}"""
    val raw = runCatching {
      strictJson.decodeFromString<PingAnswer>(broken)
    }
      .exceptionOrNull()
      ?.message
      .orEmpty()
    assertTrue(API_KEY in raw, raw)
    assertTrue(raw.length > 500, raw.length.toString())

    val result = CheckConnection().check(FakeChatClient(answer(broken)))

    assertTrue(result is ConnectionResult.Failed)
    val error = result.error
    assertTrue(error is AiError.InvalidResponse)
    assertTrue("invalid ping JSON" in error.detail)
    // The key sits before the cutoff: truncation alone would not remove it.
    assertTrue(API_KEY !in error.detail, error.detail)
    assertTrue(MASKED_API_KEY in error.detail, error.detail)
    assertEquals(500, error.detail.length)
  }

  @Test
  fun `quoted key label in a malformed reply is masked`() = runTest {
    val broken = """{"ok": "api_key=\"$API_KEY\""}"""
    val result = CheckConnection().check(FakeChatClient(answer(broken)))

    assertTrue(result is ConnectionResult.Failed)
    val error = result.error
    assertTrue(error is AiError.InvalidResponse)
    assertTrue(API_KEY !in error.detail, error.detail)
    assertTrue(MASKED_API_KEY in error.detail, error.detail)
  }

  @Test
  fun `unknown key is an invalid response`() = runTest {
    val client = FakeChatClient(answer("""{"ok": true, "surprise": 1}"""))

    val error = (CheckConnection().check(client) as ConnectionResult.Failed).error

    assertTrue(error is AiError.InvalidResponse)
  }

  @Test
  fun `client error is passed through unchanged`() = runTest {
    val error = AiError.Http(401, "unauthorized")
    val client = FakeChatClient(AiResult.Failure(error))

    assertEquals(ConnectionResult.Failed(error), CheckConnection().check(client))
    assertEquals(1, client.calls.size)
  }

  @Test
  fun `request carries the ping prompt schema and token limit`() = runTest {
    val client = FakeChatClient(answer("""{"ok": true}"""))

    CheckConnection().check(client)

    val call = client.calls.single()
    assertEquals(
      listOf(ChatMessage(ChatRole.SYSTEM, SYSTEM_PROMPT), ChatMessage(ChatRole.USER, USER_PROMPT)),
      call.messages,
    )
    assertEquals(JsonSchema.of(PingAnswer.serializer()), call.schema)
    assertEquals("ping", call.schemaName)
    assertEquals(8192, call.maxTokens)
  }

  @Test
  fun `malformed reply is scrubbed with the key owned by the client`() = runTest {
    val clientKey = "client-owned-key-A"
    val broken = """{"ok": "$clientKey is not a boolean"}"""
    val raw = runCatching {
      strictJson.decodeFromString<PingAnswer>(broken)
    }
      .exceptionOrNull()
      ?.message
      .orEmpty()
    assertTrue(clientKey in raw, raw)
    val client = FakeChatClient(answer(broken), secret = clientKey)

    val result = CheckConnection().check(client)

    assertTrue(result is ConnectionResult.Failed)
    val error = result.error
    assertTrue(error is AiError.InvalidResponse)
    assertTrue(clientKey !in error.detail, error.detail)
    assertTrue(MASKED_API_KEY in error.detail, error.detail)
    assertEquals(1, client.errorDetailCalls)
  }

  @Test
  fun `a schema rejection retries with the schema in the prompt and accepts a fenced reply`() =
    runTest {
      val client =
        FakeChatClient(
          AiResult.Failure(AiError.Http(400, "json_schema is not supported")),
          answer(
            """
            ```json
            {"ok": true}
            ```
            """
              .trimIndent(),
          ),
        )

      assertEquals(ConnectionResult.Ok, CheckConnection().check(client))

      assertEquals(2, client.calls.size)
      assertTrue(client.calls[0].withResponseFormat)
      val fallback = client.calls[1]
      assertFalse(fallback.withResponseFormat)
      assertEquals(JsonObject(emptyMap()), fallback.schema)
      assertEquals(8192, fallback.maxTokens)
      assertEquals(2, fallback.messages.size)
      assertEquals(ChatMessage(ChatRole.SYSTEM, SYSTEM_PROMPT), fallback.messages[0])
      val expectedUser =
        """
        $USER_PROMPT

        $SCHEMA_IN_PROMPT
        ${JsonSchema.of(PingAnswer.serializer())}
        """
          .trimIndent()
      assertEquals(ChatMessage(ChatRole.USER, expectedUser), fallback.messages[1])
    }

  @Test
  fun `an invalid fenced reply on the fallback path masks the client key`() = runTest {
    val clientKey = "client-owned-key-B"
    val broken =
      """
      ```json
      {"ok": "$clientKey is not a boolean"}
      ```
      """
        .trimIndent()
    val client =
      FakeChatClient(
        AiResult.Failure(AiError.Http(400, "json_schema is not supported")),
        answer(broken),
        secret = clientKey,
      )

    val result = CheckConnection().check(client)

    assertTrue(result is ConnectionResult.Failed)
    val error = result.error
    assertTrue(error is AiError.InvalidResponse)
    assertTrue("invalid ping JSON" in error.detail, error.detail)
    assertTrue(clientKey !in error.detail, error.detail)
    assertTrue(MASKED_API_KEY in error.detail, error.detail)
    assertEquals(1, client.errorDetailCalls)
    assertEquals(2, client.calls.size)
    assertFalse(client.calls[1].withResponseFormat)
  }

  @Test
  fun `other client errors never enter the fallback path`() = runTest {
    listOf(AiError.Http(400, "unknown model"), AiError.Http(401, "unauthorized")).forEach { error ->
      val client = FakeChatClient(AiResult.Failure(error))

      assertEquals(ConnectionResult.Failed(error), CheckConnection().check(client))
      assertEquals(1, client.calls.size)
      assertTrue(client.calls.single().withResponseFormat)
    }
  }

  @Test
  fun `a connection check does not change the process-wide schema cache`() = runTest {
    val baseUrl = "https://check-connection.invalid/v1"
    val model = "check-connection-model"
    assertFalse(SchemaSupportCache.processWide.isUnsupported(baseUrl, model))
    val client =
      FakeChatClient(
        AiResult.Failure(AiError.Http(400, "response_format not supported")),
        answer("""{"ok": true}"""),
      )

    assertEquals(ConnectionResult.Ok, CheckConnection().check(client))

    assertFalse(SchemaSupportCache.processWide.isUnsupported(baseUrl, model))
    assertEquals(2, client.calls.size)
  }
}
