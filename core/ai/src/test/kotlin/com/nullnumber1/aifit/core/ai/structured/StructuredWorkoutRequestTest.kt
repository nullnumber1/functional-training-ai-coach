package com.nullnumber1.aifit.core.ai.structured

import com.nullnumber1.aifit.core.ai.client.AiConfig
import com.nullnumber1.aifit.core.ai.client.AiError
import com.nullnumber1.aifit.core.ai.client.AiResult
import com.nullnumber1.aifit.core.ai.client.ChatClient
import com.nullnumber1.aifit.core.ai.client.ChatCompletion
import com.nullnumber1.aifit.core.ai.client.ChatCompletionRequest
import com.nullnumber1.aifit.core.ai.client.ChatMessage
import com.nullnumber1.aifit.core.ai.client.ChatRole
import com.nullnumber1.aifit.core.ai.client.KtorChatClient
import com.nullnumber1.aifit.core.ai.client.MASKED_API_KEY
import com.nullnumber1.aifit.core.ai.client.StreamUpdate
import com.nullnumber1.aifit.core.ai.client.Usage
import com.nullnumber1.aifit.core.ai.client.scrubAndTruncate
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.SchemaDialect
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.WorkoutValidator
import com.nullnumber1.aifit.core.model.workoutPlanSchema
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteReadChannel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val TARGET_MINUTES = 30
private const val API_KEY = "test-secret-key"
private val firstUsage = Usage(promptTokens = 10, completionTokens = 20)
private val secondUsage = Usage(promptTokens = 12, completionTokens = 23)
private val thirdUsage = Usage(promptTokens = 7, completionTokens = 11)
private val messages =
  listOf(
    ChatMessage(ChatRole.SYSTEM, "system prompt"),
    ChatMessage(ChatRole.USER, "user prompt"),
  )

private val validPlan =
  WorkoutPlan(
    title = "Strength session",
    rationale = "A balanced push and pull session.",
    estimatedMinutes = TARGET_MINUTES,
    blocks =
      listOf(
        Block(
          kind = BlockKind.Strength,
          format = BlockFormat.Sets,
          timer = TimerSpec(null, null, null, null, null, null),
          items =
            listOf(
              Item(
                exerciseId = "squat",
                newExercise = null,
                sets = 3,
                reps = 8,
                timeSec = null,
                distanceM = null,
                calories = null,
                load = Load(kg = 60.0, rpe = null, percent1rm = null),
                restSec = 90,
                note = null,
              ),
            ),
          note = null,
        ),
      ),
  )
private val invalidPlan = validPlan.copy(title = " ", estimatedMinutes = 15)
private val planJson = Json.encodeToString(validPlan)
private val invalidPlanJson = Json.encodeToString(invalidPlan)
private val validator =
  WorkoutValidator(catalog = mapOf("squat" to emptyList()), availableEquipment = emptySet())
private val strictJson = Json { ignoreUnknownKeys = false }

private const val ANTHROPIC_BASE_URL = "https://api.anthropic.com/v1/"
private const val OPENAI_BASE_URL = "https://api.openai.com/v1/"
private const val FALLBACK_BASE_URL = "https://fallback.example/v1/"
private const val FALLBACK_MODEL = "fallback-model"
private val unsupportedError = AiError.Http(400, "response_format is not supported")
private val fencedPlan =
  """
  Here is the plan:
  ```json
  $planJson
  ```
  Done.
  """
    .trimIndent()
private val jsonHeaders =
  headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
private val sseHeaders = headersOf(HttpHeaders.ContentType, ContentType.Text.EventStream.toString())

/** The mock must race the stream's virtual-time idle timer on the test scheduler. */
private fun engineOn(
  dispatcher: CoroutineDispatcher,
  handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
): MockEngine =
  MockEngine(
    MockEngineConfig().apply {
      this.dispatcher = dispatcher
      addHandler(handler)
    },
  )

private val twoBlockPlan =
  validPlan.copy(
    blocks =
      listOf(
        validPlan.blocks.single(),
        validPlan.blocks.single().copy(kind = BlockKind.Mobility, format = BlockFormat.Flow),
      ),
  )
private val twoBlockPlanJson = Json.encodeToString(twoBlockPlan)

private fun sseBody(
  chunks: List<String>,
  usage: Usage = firstUsage,
  finish: Boolean = true,
): String = buildString {
  chunks.forEach { chunk ->
    append("""data: {"choices":[{"delta":{"content":""")
    append(Json.encodeToString(chunk))
    append("}}]}\n\n")
  }
  if (finish) {
    val usageJson =
      """{"prompt_tokens":${usage.promptTokens},"completion_tokens":${usage.completionTokens}}"""
    appendLine("""data: {"choices":[{"delta":{},"finish_reason":"stop"}],"usage":$usageJson}""")
    appendLine()
    appendLine("data: [DONE]")
    appendLine()
  }
}

private suspend fun rawRequestJson(request: HttpRequestData): JsonObject =
  Json.parseToJsonElement(request.body.toByteArray().decodeToString()) as JsonObject

private fun splitPlanByBlocks(json: String): List<String> {
  val firstBlockEnd = json.indexOf("},{\"kind\"")
  check(firstBlockEnd > 0) { "expected two blocks in $json" }
  val splitBeforeFirst = firstBlockEnd / 2
  val splitAfterFirst = firstBlockEnd + 1
  val splitMidSecond = (splitAfterFirst + json.length) / 2
  return listOf(
    json.substring(0, splitBeforeFirst),
    json.substring(splitBeforeFirst, splitAfterFirst),
    json.substring(splitAfterFirst, splitMidSecond),
    json.substring(splitMidSecond),
  )
}

private data class StreamScript(
  val updates: List<StreamUpdate>,
  val result: AiResult<ChatCompletion>,
)

private class StreamingFakeChatClient(vararg scripts: StreamScript) : ChatClient {
  val calls = mutableListOf<Call>()
  private val queued = scripts.toMutableList()

  override suspend fun complete(
    messages: List<ChatMessage>,
    schema: JsonObject,
    schemaName: String,
    maxTokens: Int,
  ): AiResult<ChatCompletion> = error("streaming request must call completeStream")

  override suspend fun completeText(
    messages: List<ChatMessage>,
    maxTokens: Int,
  ): AiResult<ChatCompletion> = error("streaming request must call completeTextStream")

  override suspend fun completeStream(
    messages: List<ChatMessage>,
    schema: JsonObject,
    schemaName: String,
    maxTokens: Int,
    onUpdate: suspend (StreamUpdate) -> Unit,
  ): AiResult<ChatCompletion> {
    calls += Call(messages, schema, schemaName, maxTokens, withResponseFormat = true)
    return runNext(onUpdate)
  }

  override suspend fun completeTextStream(
    messages: List<ChatMessage>,
    maxTokens: Int,
    onUpdate: suspend (StreamUpdate) -> Unit,
  ): AiResult<ChatCompletion> {
    calls += Call(messages, JsonObject(emptyMap()), "text", maxTokens, withResponseFormat = false)
    return runNext(onUpdate)
  }

  private suspend fun runNext(
    onUpdate: suspend (StreamUpdate) -> Unit,
  ): AiResult<ChatCompletion> {
    check(queued.isNotEmpty()) { "unexpected extra streaming call" }
    val script = queued.removeAt(0)
    script.updates.forEach { onUpdate(it) }
    return script.result
  }

  override fun close() = Unit
}

private fun deltasFor(chunks: List<String>): List<StreamUpdate> {
  var total = 0
  return chunks.map { text ->
    total += text.length
    StreamUpdate.Delta(text, total)
  }
}

private val omittedPlanJson =
  """
  {
    "title": "Strength session",
    "rationale": "A balanced push and pull session.",
    "estimatedMinutes": 30,
    "blocks": [
      {
        "kind": "strength",
        "format": "sets",
        "timer": {},
        "items": [
          {
            "exerciseId": "squat",
            "sets": 3,
            "reps": 8,
            "load": { "kg": 60.0 },
            "restSec": 90
          }
        ]
      }
    ]
  }
  """
    .trimIndent()

private fun completionBody(content: String) =
  """
  {"choices":[{"message":{"content":${Json.encodeToString(content)},"refusal":null},
  "finish_reason":"stop"}],"usage":{"prompt_tokens":10,"completion_tokens":20}}
  """
    .trimIndent()

private fun engineReturning(content: String) = MockEngine {
  respond(completionBody(content), HttpStatusCode.OK, jsonHeaders)
}

private suspend fun sentRequest(request: HttpRequestData): ChatCompletionRequest =
  Json.decodeFromString(request.body.toByteArray().decodeToString())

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

private fun answer(content: String, usage: Usage = firstUsage) =
  AiResult.Success(ChatCompletion(content, usage, "stop"))

private fun addedMessages(call: Call) = call.messages.drop(messages.size)

class StructuredWorkoutRequestTest {

  @Test
  fun `valid plan succeeds on first attempt with generated schema and usage`() = runTest {
    val client = FakeChatClient(answer(planJson, firstUsage))
    val result =
      StructuredWorkoutRequest(client, validator, ANTHROPIC_BASE_URL)(messages, TARGET_MINUTES)

    assertTrue(result is StructuredWorkoutResult.Success)
    assertEquals(validPlan, result.plan)
    assertEquals(1, result.attempts)
    assertEquals(firstUsage, result.usage)
    val call = client.calls.single()
    assertEquals(messages, call.messages)
    assertEquals(workoutPlanSchema(SchemaDialect.Anthropic), call.schema)
    assertEquals("workout_plan", call.schemaName)
    assertEquals(8192, call.maxTokens)
  }

  @Test
  fun `a title with a check-in value is scrubbed before the plan succeeds`() = runTest {
    val titled = validPlan.copy(title = "Strength session RPE 7")
    val client = FakeChatClient(answer(Json.encodeToString(titled), firstUsage))
    val result =
      StructuredWorkoutRequest(client, validator, ANTHROPIC_BASE_URL)(messages, TARGET_MINUTES)

    assertTrue(result is StructuredWorkoutResult.Success, result.toString())
    assertEquals("Strength session", result.plan.title)
    assertEquals(1, result.attempts)
  }

  @Test
  fun `omitted optional fields decode as null`() = runTest {
    // The Anthropic schema leaves every nullable field out of `required`; the model may omit them.
    val client = FakeChatClient(answer(omittedPlanJson, firstUsage))
    val result =
      StructuredWorkoutRequest(client, validator, ANTHROPIC_BASE_URL)(
        messages,
        TARGET_MINUTES,
      )

    assertTrue(result is StructuredWorkoutResult.Success, result.toString())
    assertEquals(validPlan, result.plan)
    assertEquals(1, result.attempts)
  }

  @Test
  fun `explicit nulls and omitted fields decode into the same plan`() = runTest {
    val withNulls = FakeChatClient(answer(planJson, firstUsage))
    val omitted = FakeChatClient(answer(omittedPlanJson, firstUsage))
    val explicit =
      StructuredWorkoutRequest(withNulls, validator, OPENAI_BASE_URL)(
        messages,
        TARGET_MINUTES,
      )
    val absent =
      StructuredWorkoutRequest(omitted, validator, OPENAI_BASE_URL)(
        messages,
        TARGET_MINUTES,
      )

    assertTrue(explicit is StructuredWorkoutResult.Success, explicit.toString())
    assertTrue(absent is StructuredWorkoutResult.Success, absent.toString())
    assertEquals(validPlan, explicit.plan)
    assertEquals(explicit.plan, absent.plan)
  }

  @Test
  fun `anthropic base url sends the anthropic schema with strict enabled`() = runTest {
    val engine = engineReturning(planJson)
    val client = KtorChatClient(AiConfig(ANTHROPIC_BASE_URL, "test-model", API_KEY), engine)
    try {
      val result =
        StructuredWorkoutRequest(client, validator, ANTHROPIC_BASE_URL)(messages, TARGET_MINUTES)

      assertTrue(result is StructuredWorkoutResult.Success, result.toString())
      val sent = sentRequest(engine.requestHistory.single())
      val format = checkNotNull(sent.responseFormat)
      assertTrue(format.jsonSchema.strict)
      assertEquals(workoutPlanSchema(SchemaDialect.Anthropic), format.jsonSchema.schema)
    } finally {
      client.close()
    }
  }

  @Test
  fun `other base urls send the openai strict schema with strict enabled`() = runTest {
    for (baseUrl in listOf(OPENAI_BASE_URL, "https://ai-gateway.internal/v1/")) {
      val engine = engineReturning(planJson)
      val client = KtorChatClient(AiConfig(baseUrl, "test-model", API_KEY), engine)
      try {
        val result = StructuredWorkoutRequest(client, validator, baseUrl)(messages, TARGET_MINUTES)

        assertTrue(result is StructuredWorkoutResult.Success, result.toString())
        val sent = sentRequest(engine.requestHistory.single())
        val format = checkNotNull(sent.responseFormat)
        assertTrue(format.jsonSchema.strict)
        assertEquals(workoutPlanSchema(SchemaDialect.OpenAiStrict), format.jsonSchema.schema)
      } finally {
        client.close()
      }
    }
  }

  @Test
  fun `unknown key is a parse error repaired on the second attempt`() = runTest {
    val rejected = planJson.replaceFirst("{", """{"surprise":true,""")
    val client = FakeChatClient(answer(rejected, firstUsage), answer(planJson, secondUsage))
    val result = StructuredWorkoutRequest(client, validator)(messages, TARGET_MINUTES)

    assertTrue(result is StructuredWorkoutResult.Success)
    assertEquals(validPlan, result.plan)
    assertEquals(2, result.attempts)
    assertEquals(Usage(22, 43), result.usage)
    assertEquals(2, client.calls.size)
    val added = addedMessages(client.calls[1])
    assertEquals(2, added.size)
    assertEquals(ChatMessage(ChatRole.ASSISTANT, rejected), added[0])
    assertEquals(ChatRole.USER, added[1].role)
    assertTrue(added[1].content.contains("surprise"), added[1].content)
    assertTrue(!added[1].content.contains(rejected), added[1].content)
  }

  @Test
  fun `validator errors are listed in the repair message`() = runTest {
    val errors = validator.validate(invalidPlan, TARGET_MINUTES)
    assertTrue(errors.isNotEmpty())
    val client = FakeChatClient(answer(invalidPlanJson, firstUsage), answer(planJson, secondUsage))
    val result = StructuredWorkoutRequest(client, validator)(messages, TARGET_MINUTES)

    assertTrue(result is StructuredWorkoutResult.Success)
    assertEquals(2, result.attempts)
    assertEquals(Usage(22, 43), result.usage)
    assertEquals(messages, client.calls[0].messages)
    val added = addedMessages(client.calls[1])
    assertEquals(2, added.size)
    assertEquals(ChatMessage(ChatRole.ASSISTANT, invalidPlanJson), added[0])
    assertEquals(ChatRole.USER, added[1].role)
    errors.forEach { assertTrue(added[1].content.contains(it), "missing error: $it") }
    assertTrue(added[1].content.contains("title is blank"))
    assertTrue(!added[1].content.contains(invalidPlanJson), added[1].content)
  }

  @Test
  fun `parse and validation errors are both listed on the next repair`() = runTest {
    val rejected = planJson.replaceFirst("{", """{"surprise":true,""")
    val client =
      FakeChatClient(
        answer(invalidPlanJson, firstUsage),
        answer(rejected, secondUsage),
        answer(planJson, thirdUsage),
      )
    val result = StructuredWorkoutRequest(client, validator)(messages, TARGET_MINUTES)

    assertTrue(result is StructuredWorkoutResult.Success)
    assertEquals(3, result.attempts)
    assertEquals(Usage(29, 54), result.usage)
    val firstRepair = addedMessages(client.calls[1])
    assertEquals(ChatMessage(ChatRole.ASSISTANT, invalidPlanJson), firstRepair[0])
    assertTrue(firstRepair[1].content.contains("title is blank"))
    val secondRepair = addedMessages(client.calls[2])
    assertEquals(4, secondRepair.size)
    assertEquals(ChatMessage(ChatRole.ASSISTANT, rejected), secondRepair[2])
    assertTrue(secondRepair[3].content.contains("surprise"), secondRepair[3].content)
    assertTrue(!secondRepair[3].content.contains(rejected), secondRepair[3].content)
  }

  @Test
  fun `unlabelled key in a malformed plan is masked and truncated`() = runTest {
    val brokenKey = "$API_KEY ${"x".repeat(700)}"
    val broken = planJson.replaceFirst("{", """{"$brokenKey":true,""")
    val raw = runCatching {
      strictJson.decodeFromString<WorkoutPlan>(broken)
    }
      .exceptionOrNull()
      ?.message
      .orEmpty()
    assertTrue(API_KEY in raw, raw)
    assertTrue(raw.length > 500, raw.length.toString())

    val client =
      FakeChatClient(
        answer(broken, firstUsage),
        answer(broken, secondUsage),
        answer(broken, thirdUsage),
      )
    val result = StructuredWorkoutRequest(client, validator)(messages, TARGET_MINUTES)

    assertTrue(result is StructuredWorkoutResult.Failure)
    assertEquals(StructuredFailureReason.RetriesExhausted, result.reason)
    val detail = result.errors.single()
    assertTrue("invalid workout JSON" in detail)
    assertEquals(500, detail.length)
    // The key sits before the cutoff: truncation alone would not remove it.
    assertTrue(API_KEY !in detail, detail)
    assertTrue(MASKED_API_KEY in detail, detail)
  }

  @Test
  fun `quoted json key in a malformed plan is masked`() = runTest {
    val broken = planJson.dropLast(1) + """, "api_key": "$API_KEY"}"""
    val raw = runCatching {
      strictJson.decodeFromString<WorkoutPlan>(broken)
    }
      .exceptionOrNull()
      ?.message
      .orEmpty()
    assertTrue(API_KEY in raw, raw)

    val client =
      FakeChatClient(
        answer(broken, firstUsage),
        answer(broken, secondUsage),
        answer(broken, thirdUsage),
      )
    val result = StructuredWorkoutRequest(client, validator)(messages, TARGET_MINUTES)

    assertTrue(result is StructuredWorkoutResult.Failure)
    val detail = result.errors.single()
    assertTrue(API_KEY !in detail, detail)
    assertTrue(MASKED_API_KEY in detail, detail)
  }

  @Test
  fun `malformed plan is scrubbed with the key owned by the client`() = runTest {
    val clientKey = "client-owned-key-A"
    val broken = planJson.replaceFirst("{", """{"$clientKey":true,""")
    val raw = runCatching {
      strictJson.decodeFromString<WorkoutPlan>(broken)
    }
      .exceptionOrNull()
      ?.message
      .orEmpty()
    assertTrue(clientKey in raw, raw)
    val client =
      FakeChatClient(
        answer(broken, firstUsage),
        answer(broken, secondUsage),
        answer(broken, thirdUsage),
        secret = clientKey,
      )

    val result = StructuredWorkoutRequest(client, validator)(messages, TARGET_MINUTES)

    assertTrue(result is StructuredWorkoutResult.Failure)
    val detail = result.errors.single()
    assertTrue(clientKey !in detail, detail)
    assertTrue(MASKED_API_KEY in detail, detail)
    assertEquals(3, client.errorDetailCalls)
  }

  @Test
  fun `retries are exhausted after two repairs`() = runTest {
    val errors = validator.validate(invalidPlan, TARGET_MINUTES)
    val client =
      FakeChatClient(
        answer(invalidPlanJson, firstUsage),
        answer(invalidPlanJson, secondUsage),
        answer(invalidPlanJson, thirdUsage),
      )
    val result = StructuredWorkoutRequest(client, validator)(messages, TARGET_MINUTES)

    assertTrue(result is StructuredWorkoutResult.Failure)
    assertEquals(StructuredFailureReason.RetriesExhausted, result.reason)
    assertEquals(errors, result.errors)
    assertEquals(3, result.attempts)
    assertEquals(Usage(29, 54), result.usage)
    assertEquals(3, client.calls.size)
    client.calls.forEachIndexed { index, call ->
      val added = addedMessages(call)
      assertEquals(index * 2, added.size)
      for (i in added.indices) {
        if (i % 2 == 0) {
          assertEquals(ChatRole.ASSISTANT, added[i].role)
          assertEquals(invalidPlanJson, added[i].content)
        } else {
          assertEquals(ChatRole.USER, added[i].role)
          errors.forEach { error ->
            assertTrue(added[i].content.contains(error), "missing error: $error")
          }
        }
      }
    }
  }

  @Test
  fun `client error fails without repair attempts`() = runTest {
    val error = AiError.RateLimited(30)
    val client = FakeChatClient(AiResult.Failure(error))
    val result = StructuredWorkoutRequest(client, validator)(messages, TARGET_MINUTES)

    assertTrue(result is StructuredWorkoutResult.Failure)
    assertEquals(StructuredFailureReason.ClientError(error), result.reason)
    assertEquals(emptyList<String>(), result.errors)
    assertEquals(1, result.attempts)
    assertEquals(Usage(0, 0), result.usage)
    assertEquals(1, client.calls.size)
    assertEquals(messages, client.calls.single().messages)
  }

  @Test
  fun `client error after a rejected answer keeps attempts and spent usage`() = runTest {
    val error = AiError.Timeout
    val client = FakeChatClient(answer(invalidPlanJson, firstUsage), AiResult.Failure(error))
    val result = StructuredWorkoutRequest(client, validator)(messages, TARGET_MINUTES)

    assertTrue(result is StructuredWorkoutResult.Failure)
    assertEquals(StructuredFailureReason.ClientError(error), result.reason)
    assertEquals(emptyList<String>(), result.errors)
    assertEquals(2, result.attempts)
    assertEquals(firstUsage, result.usage)
    assertEquals(2, client.calls.size)
  }

  @Test
  fun `caller check errors are repaired within the same budget of three requests`() = runTest {
    val client =
      FakeChatClient(
        answer(planJson, firstUsage),
        answer(planJson, secondUsage),
        answer(planJson, thirdUsage),
      )
    val checked = mutableListOf<WorkoutPlan>()
    val result =
      StructuredWorkoutRequest(client, validator)(
        messages,
        TARGET_MINUTES,
        check = {
          checked += it
          listOf("caller rejected the plan")
        },
      )

    assertTrue(result is StructuredWorkoutResult.Failure)
    assertEquals(StructuredFailureReason.RetriesExhausted, result.reason)
    assertEquals(listOf("caller rejected the plan"), result.errors)
    assertEquals(3, result.attempts)
    assertEquals(3, client.calls.size)
    assertEquals(List(3) { validPlan }, checked)
    val repair = addedMessages(client.calls[1])[1]
    assertTrue("caller rejected the plan" in repair.content, repair.content)
  }

  @Test
  fun `schema rejection retries without response format and accepts a fenced plan`() = runTest {
    val client = FakeChatClient(AiResult.Failure(unsupportedError), answer(fencedPlan, secondUsage))
    val result =
      StructuredWorkoutRequest(
        client,
        validator,
        FALLBACK_BASE_URL,
        FALLBACK_MODEL,
        SchemaSupportCache(),
      )(messages, TARGET_MINUTES)

    assertTrue(result is StructuredWorkoutResult.Success, result.toString())
    assertEquals(validPlan, result.plan)
    assertEquals(2, result.attempts)
    assertEquals(secondUsage, result.usage)
    assertEquals(2, client.calls.size)
    assertTrue(client.calls[0].withResponseFormat)
    assertTrue(!client.calls[1].withResponseFormat)
    assertEquals(messages, client.calls[0].messages)
    assertEquals(8192, client.calls[1].maxTokens)
    assertEquals(messages.size, client.calls[1].messages.size)
    val lastUser = client.calls[1].messages.last()
    assertEquals(ChatRole.USER, lastUser.role)
    val promptPrefix =
      """
      user prompt

      $SCHEMA_IN_PROMPT
      """
        .trimIndent() + '\n'
    assertTrue(lastUser.content.startsWith(promptPrefix), lastUser.content)
    assertTrue(lastUser.content.endsWith(workoutPlanSchema(SchemaDialect.OpenAiStrict).toString()))
  }

  @Test
  fun `invalid plan on the fallback path is repaired without response format`() = runTest {
    val rejected =
      """
      ```json
      $invalidPlanJson
      ```
      """
        .trimIndent()
    val client =
      FakeChatClient(
        AiResult.Failure(unsupportedError),
        answer(rejected, firstUsage),
        answer(fencedPlan, secondUsage),
      )
    val result =
      StructuredWorkoutRequest(
        client,
        validator,
        FALLBACK_BASE_URL,
        FALLBACK_MODEL,
        SchemaSupportCache(),
      )(messages, TARGET_MINUTES)

    assertTrue(result is StructuredWorkoutResult.Success, result.toString())
    assertEquals(3, result.attempts)
    assertEquals(Usage(22, 43), result.usage)
    assertEquals(3, client.calls.size)
    assertTrue(client.calls[0].withResponseFormat)
    assertTrue(!client.calls[1].withResponseFormat)
    assertTrue(!client.calls[2].withResponseFormat)
    val repair = client.calls[2].messages.drop(messages.size)
    assertEquals(2, repair.size)
    assertEquals(ChatMessage(ChatRole.ASSISTANT, rejected), repair[0])
    assertEquals(ChatRole.USER, repair[1].role)
    assertTrue(repair[1].content.contains("title is blank"))
  }

  @Test
  fun `fallback path stops after two repairs`() = runTest {
    val client =
      FakeChatClient(
        AiResult.Failure(unsupportedError),
        answer(invalidPlanJson, firstUsage),
        answer(invalidPlanJson, secondUsage),
        answer(invalidPlanJson, thirdUsage),
      )
    val result =
      StructuredWorkoutRequest(
        client,
        validator,
        FALLBACK_BASE_URL,
        FALLBACK_MODEL,
        SchemaSupportCache(),
      )(messages, TARGET_MINUTES)

    assertTrue(result is StructuredWorkoutResult.Failure)
    assertEquals(StructuredFailureReason.RetriesExhausted, result.reason)
    assertEquals(4, result.attempts)
    assertEquals(Usage(29, 54), result.usage)
    assertEquals(4, client.calls.size)
    client.calls.drop(1).forEach { assertTrue(!it.withResponseFormat) }
  }

  @Test
  fun `other 400 bodies and server errors never enter the fallback path`() = runTest {
    val errors =
      listOf(AiError.Http(400, "invalid api key"), AiError.Http(500, "response_format rejected"))
    errors.forEach { error ->
      val client = FakeChatClient(AiResult.Failure(error))
      val result = StructuredWorkoutRequest(client, validator)(messages, TARGET_MINUTES)

      assertTrue(result is StructuredWorkoutResult.Failure)
      assertEquals(StructuredFailureReason.ClientError(error), result.reason)
      assertEquals(1, result.attempts)
      assertEquals(1, client.calls.size)
      assertTrue(client.calls.single().withResponseFormat)
    }
  }

  @Test
  fun `known unsupported pairs start in fallback mode and other pairs keep the schema`() = runTest {
    val cache = SchemaSupportCache()
    val first = FakeChatClient(AiResult.Failure(unsupportedError), answer(fencedPlan, secondUsage))
    StructuredWorkoutRequest(
      client = first,
      validator = validator,
      baseUrl = FALLBACK_BASE_URL,
      model = FALLBACK_MODEL,
      schemaSupport = cache,
    )(messages, TARGET_MINUTES)
    assertEquals(2, first.calls.size)
    assertTrue(cache.isUnsupported(FALLBACK_BASE_URL, FALLBACK_MODEL))

    val second = FakeChatClient(answer(planJson))
    val secondResult =
      StructuredWorkoutRequest(second, validator, FALLBACK_BASE_URL, FALLBACK_MODEL, cache)(
        messages,
        TARGET_MINUTES,
      )
    assertTrue(secondResult is StructuredWorkoutResult.Success, secondResult.toString())
    assertEquals(1, secondResult.attempts)
    assertEquals(1, second.calls.size)
    assertTrue(!second.calls.single().withResponseFormat)
    assertTrue(second.calls.single().messages.last().content.contains(SCHEMA_IN_PROMPT))

    listOf(FALLBACK_BASE_URL to "other-model", "https://other.example/v1" to FALLBACK_MODEL)
      .forEach { (baseUrl, model) ->
        val client = FakeChatClient(answer(planJson))
        val result =
          StructuredWorkoutRequest(client, validator, baseUrl, model, cache)(
            messages,
            TARGET_MINUTES,
          )
        assertTrue(result is StructuredWorkoutResult.Success, result.toString())
        assertTrue(client.calls.single().withResponseFormat)
      }
  }

  @Test
  fun `primary path still rejects a fenced answer instead of unwrapping it`() = runTest {
    val client =
      FakeChatClient(
        answer(fencedPlan),
        answer(fencedPlan),
        answer(fencedPlan),
      )
    val result = StructuredWorkoutRequest(client, validator)(messages, TARGET_MINUTES)

    assertTrue(result is StructuredWorkoutResult.Failure)
    assertEquals(StructuredFailureReason.RetriesExhausted, result.reason)
    assertEquals(3, result.attempts)
    assertEquals(3, client.calls.size)
  }
}

class StructuredWorkoutRequestStreamTest {

  @Test
  fun `sse stream reports connecting receiving block progress and validating`() = runTest {
    val chunks = splitPlanByBlocks(twoBlockPlanJson)
    val engine =
      engineOn(StandardTestDispatcher(testScheduler)) {
        respond(ByteReadChannel(sseBody(chunks, firstUsage)), HttpStatusCode.OK, sseHeaders)
      }
    val client = KtorChatClient(AiConfig(OPENAI_BASE_URL, "test-model", API_KEY), engine) {}
    val progress = mutableListOf<WorkoutStreamProgress>()
    try {
      val result =
        StructuredWorkoutRequest(client, validator, OPENAI_BASE_URL)(
          messages = messages,
          targetMinutes = TARGET_MINUTES,
          onProgress = { progress += it },
        )

      assertTrue(result is StructuredWorkoutResult.Success, result.toString())
      assertEquals(twoBlockPlan, result.plan)
      assertEquals(WorkoutStreamProgress(WorkoutStreamStage.Connecting, 0, 0), progress.first())
      assertEquals(
        WorkoutStreamProgress(WorkoutStreamStage.Validating, twoBlockPlanJson.length, 2),
        progress.last(),
      )
      val receiving = progress.drop(1).dropLast(1)
      assertEquals(chunks.size, receiving.size)
      assertTrue(receiving.all { it.stage == WorkoutStreamStage.Receiving })
      assertEquals(
        receiving.map { it.receivedChars }.sorted().distinct(),
        receiving.map { it.receivedChars },
      )
      assertEquals(listOf(0, 1, 1, 2), receiving.map { it.completedBlocks })
    } finally {
      client.close()
    }
  }

  @Test
  fun `repair attempt emits repairing with zeroed counters and reset clears repair progress`() =
    runTest {
      val firstChunks = listOf(invalidPlanJson.take(40), invalidPlanJson.drop(40))
      val secondChunks = splitPlanByBlocks(twoBlockPlanJson)
      val partialBeforeReset = secondChunks.take(2)
      val repairUpdates =
        deltasFor(partialBeforeReset) + StreamUpdate.Reset + deltasFor(secondChunks)
      val client =
        StreamingFakeChatClient(
          StreamScript(deltasFor(firstChunks), answer(invalidPlanJson, firstUsage)),
          StreamScript(repairUpdates, answer(twoBlockPlanJson, secondUsage)),
        )
      val progress = mutableListOf<WorkoutStreamProgress>()

      val result =
        StructuredWorkoutRequest(client, validator)(
          messages = messages,
          targetMinutes = TARGET_MINUTES,
          onProgress = { progress += it },
        )

      assertTrue(result is StructuredWorkoutResult.Success, result.toString())
      assertEquals(2, result.attempts)
      assertEquals(Usage(22, 43), result.usage)
      val firstValidatingIdx = progress.indexOfFirst { it.stage == WorkoutStreamStage.Validating }
      assertTrue(firstValidatingIdx > 0)
      assertEquals(
        WorkoutStreamProgress(WorkoutStreamStage.Validating, invalidPlanJson.length, 1),
        progress[firstValidatingIdx],
      )
      val repairEvents = progress.drop(firstValidatingIdx + 1)
      assertEquals(WorkoutStreamProgress(WorkoutStreamStage.Repairing, 0, 0), repairEvents.first())
      assertEquals(
        WorkoutStreamProgress(WorkoutStreamStage.Validating, twoBlockPlanJson.length, 2),
        repairEvents.last(),
      )
      val repairBody = repairEvents.drop(1).dropLast(1)
      assertTrue(repairBody.all { it.stage == WorkoutStreamStage.Repairing })
      val resetIdx = repairBody.indexOfFirst { it.receivedChars == 0 && it.completedBlocks == 0 }
      assertTrue(resetIdx > 0, "expected Reset event inside repair attempt: $repairBody")
      assertEquals(1, repairBody[resetIdx - 1].completedBlocks)
      assertEquals(listOf(0, 1, 1, 2), repairBody.drop(resetIdx + 1).map { it.completedBlocks })
    }

  @Test
  fun `stream reset after cut attempt restarts block counter from zero`() = runTest {
    val chunks = splitPlanByBlocks(twoBlockPlanJson)
    var calls = 0
    val engine =
      engineOn(StandardTestDispatcher(testScheduler)) {
        calls++
        if (calls == 1) {
          respond(
            ByteReadChannel(sseBody(chunks.take(2), finish = false)),
            HttpStatusCode.OK,
            sseHeaders,
          )
        } else {
          respond(ByteReadChannel(sseBody(chunks, firstUsage)), HttpStatusCode.OK, sseHeaders)
        }
      }
    val client = KtorChatClient(AiConfig(OPENAI_BASE_URL, "test-model", API_KEY), engine) {}
    val progress = mutableListOf<WorkoutStreamProgress>()
    try {
      val result =
        StructuredWorkoutRequest(client, validator, OPENAI_BASE_URL)(
          messages = messages,
          targetMinutes = TARGET_MINUTES,
          onProgress = { progress += it },
        )

      assertTrue(result is StructuredWorkoutResult.Success, result.toString())
      assertEquals(2, calls)
      assertEquals(1, result.attempts)
      val resetIdx = progress.drop(1).indexOfFirst { it.stage == WorkoutStreamStage.Connecting } + 1
      assertTrue(resetIdx > 1, "expected Connecting reset snapshot in $progress")
      assertEquals(WorkoutStreamProgress(WorkoutStreamStage.Connecting, 0, 0), progress[resetIdx])
      assertEquals(1, progress[resetIdx - 1].completedBlocks)
      val afterResetReceiving = progress.drop(resetIdx + 1).dropLast(1)
      assertEquals(listOf(0, 1, 1, 2), afterResetReceiving.map { it.completedBlocks })
      assertEquals(
        WorkoutStreamProgress(WorkoutStreamStage.Validating, twoBlockPlanJson.length, 2),
        progress.last(),
      )
    } finally {
      client.close()
    }
  }

  @Test
  fun `streaming fallback path retries without response format and reports fenced block progress`() =
    runTest {
      val fencedTwoBlocks =
        """
        ```json
        $twoBlockPlanJson
        ```
        """
          .trimIndent()
      val chunks = splitPlanByBlocks(fencedTwoBlocks)
      var calls = 0
      val engine =
        engineOn(StandardTestDispatcher(testScheduler)) {
          calls++
          if (calls == 1) {
            respond("json_schema is not supported", HttpStatusCode.BadRequest, jsonHeaders)
          } else {
            respond(
              ByteReadChannel(sseBody(chunks, secondUsage)),
              HttpStatusCode.OK,
              sseHeaders,
            )
          }
        }
      val client = KtorChatClient(AiConfig(FALLBACK_BASE_URL, FALLBACK_MODEL, API_KEY), engine) {}
      val progress = mutableListOf<WorkoutStreamProgress>()
      try {
        val result =
          StructuredWorkoutRequest(
            client,
            validator,
            FALLBACK_BASE_URL,
            FALLBACK_MODEL,
            SchemaSupportCache(),
          )(
            messages = messages,
            targetMinutes = TARGET_MINUTES,
            onProgress = { progress += it },
          )

        assertTrue(result is StructuredWorkoutResult.Success, result.toString())
        assertEquals(twoBlockPlan, result.plan)
        assertEquals(2, result.attempts)
        assertEquals(2, engine.requestHistory.size)
        val fallbackWire = rawRequestJson(engine.requestHistory[1])
        assertFalse("response_format" in fallbackWire, fallbackWire.toString())
        assertEquals(JsonPrimitive(true), fallbackWire["stream"])
        assertEquals(WorkoutStreamProgress(WorkoutStreamStage.Connecting, 0, 0), progress[0])
        assertEquals(WorkoutStreamProgress(WorkoutStreamStage.Connecting, 0, 0), progress[1])
        val receiving = progress.drop(2).dropLast(1)
        assertTrue(receiving.all { it.stage == WorkoutStreamStage.Receiving })
        assertEquals(listOf(0, 1, 1, 2), receiving.map { it.completedBlocks })
        assertEquals(
          WorkoutStreamProgress(WorkoutStreamStage.Validating, fencedTwoBlocks.length, 2),
          progress.last(),
        )
      } finally {
        client.close()
      }
    }
}
