package com.nullnumber1.aifit.core.ai.acceptance

import com.nullnumber1.aifit.core.ai.client.AiConfig
import com.nullnumber1.aifit.core.ai.client.AiError
import com.nullnumber1.aifit.core.ai.client.AiResult
import com.nullnumber1.aifit.core.ai.client.ChatClient
import com.nullnumber1.aifit.core.ai.client.ChatRole
import com.nullnumber1.aifit.core.ai.client.KtorChatClient
import com.nullnumber1.aifit.core.ai.debrief.DebriefExchange
import com.nullnumber1.aifit.core.ai.debrief.DebriefOutcome
import com.nullnumber1.aifit.core.ai.debrief.DebriefRequest
import com.nullnumber1.aifit.core.ai.debrief.SetFact
import com.nullnumber1.aifit.core.ai.debrief.completeResult
import com.nullnumber1.aifit.core.ai.debrief.debriefInput
import com.nullnumber1.aifit.core.ai.structured.SchemaSupportCache
import com.nullnumber1.aifit.core.ai.structured.StructuredWorkoutRequest
import com.nullnumber1.aifit.core.ai.structured.StructuredWorkoutResult
import com.nullnumber1.aifit.core.ai.usecase.ChatClientProvider
import com.nullnumber1.aifit.core.ai.usecase.CheckConnection
import com.nullnumber1.aifit.core.ai.usecase.ConnectionResult
import com.nullnumber1.aifit.core.ai.usecase.FakeCatalog
import com.nullnumber1.aifit.core.ai.usecase.FakeEquipmentPool
import com.nullnumber1.aifit.core.ai.usecase.FakeJournal
import com.nullnumber1.aifit.core.ai.usecase.FakePlaces
import com.nullnumber1.aifit.core.ai.usecase.FakeProfile
import com.nullnumber1.aifit.core.ai.usecase.FakeSettings
import com.nullnumber1.aifit.core.ai.usecase.FakeWorkouts
import com.nullnumber1.aifit.core.ai.usecase.GenerateWorkout
import com.nullnumber1.aifit.core.ai.usecase.GenerationOutcome
import com.nullnumber1.aifit.core.ai.usecase.KEY
import com.nullnumber1.aifit.core.ai.usecase.ReworkOutcome
import com.nullnumber1.aifit.core.ai.usecase.ReworkWorkout
import com.nullnumber1.aifit.core.ai.usecase.ai
import com.nullnumber1.aifit.core.ai.usecase.catalog
import com.nullnumber1.aifit.core.ai.usecase.checkin
import com.nullnumber1.aifit.core.ai.usecase.fixedClock
import com.nullnumber1.aifit.core.ai.usecase.inventory
import com.nullnumber1.aifit.core.ai.usecase.placeWith
import com.nullnumber1.aifit.core.ai.usecase.profile
import com.nullnumber1.aifit.core.ai.usecase.zone
import com.nullnumber1.aifit.core.ai.weather.FakeWeather
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private val jsonHeaders =
  headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

private val pingCompletionBody =
  """
  {"choices":[
    {"message":{"role":"assistant","content":"{\"ok\": true}"},"finish_reason":"stop"}
  ],
   "usage":{"prompt_tokens":1,"completion_tokens":1}}
  """
    .trimIndent()

private fun reworkRecord(): WorkoutRecord =
  WorkoutRecord(
    id = "w1",
    createdAt = Instant.fromEpochMilliseconds(1_794_000_000_000L),
    status = WorkoutStatus.InProgress,
    checkin = checkin,
    plan = sessionPlan(),
    promptVersion = 1,
    edits = emptyList(),
    setLogs = emptyList(),
    metconResults = emptyList(),
    feedback = null,
    completedAt = null,
  )

private fun generator(client: ChatClient): GenerateWorkout =
  GenerateWorkout(
    FakeSettings(limitAi, KEY),
    FakeProfile(profile),
    FakePlaces(listOf(placeWith(inventory))),
    FakeEquipmentPool(),
    FakeCatalog(catalog),
    FakeWorkouts(emptyList(), mutableListOf()),
    FakeJournal(null),
    ChatClientProvider { client },
    FakeWeather(),
    fixedClock,
    zone,
  )

private fun reworker(client: ChatClient, record: WorkoutRecord = reworkRecord()): ReworkWorkout =
  ReworkWorkout(
    FakeSettings(limitAi, KEY),
    FakeProfile(profile),
    FakePlaces(listOf(placeWith(inventory))),
    FakeEquipmentPool(),
    FakeCatalog(catalog),
    FakeWorkouts(listOf(record), mutableListOf(), mutableListOf()),
    FakeJournal(null),
    ChatClientProvider { client },
    FakeWeather(),
    fixedClock,
    zone,
  )

/**
 * Acceptance tests of #719: every AI request whose answer can be cut off by reasoning is sent with
 * an output limit of 8192 tokens.
 *
 * Generation and rework share [StructuredWorkoutRequest], so its fallback and repair tests cover
 * both; rework is also driven through [ReworkWorkout] to show that this is the request it uses. The
 * number is written in every assertion on purpose: a test reading the production constant could not
 * notice a wrong value, and no output limit may be left in another place.
 */
class OutputLimitAcceptanceTest {

  @Test
  fun `generation sends 8192 tokens`() = runTest {
    val client = RecordingChatClient(answer(sessionPlanJson()))

    assertTrue(generator(client).generate(checkin) is GenerationOutcome.Generated)

    val request = client.sent.single()
    assertEquals(8192, request.maxTokens)
    assertEquals("workout_plan", request.schemaName)
    assertTrue(request.withResponseFormat)
    assertEquals(ChatRole.SYSTEM, request.messages.first().role)
    assertEquals(ChatRole.USER, request.messages.last().role)
  }

  @Test
  fun `rework sends 8192 tokens`() = runTest {
    val record = reworkRecord()
    val client = RecordingChatClient(answer(sessionPlanJson(record.plan)))

    assertEquals(ReworkOutcome.Reworked, reworker(client, record).rework(record.id, "keep it"))

    val request = client.sent.single()
    assertEquals(8192, request.maxTokens)
    assertEquals("workout_plan", request.schemaName)
    assertTrue(request.withResponseFormat)
  }

  @Test
  fun `structured fallback without response format sends 8192 tokens`() = runTest {
    val client =
      RecordingChatClient(
        AiResult.Failure(AiError.Http(400, "response_format is not supported")),
        answer(
          """
          ```json
          ${sessionPlanJson()}
          ```
          """
            .trimIndent(),
        ),
      )

    val result =
      StructuredWorkoutRequest(
        client,
        sessionValidator,
        FALLBACK_BASE_URL,
        FALLBACK_MODEL,
        SchemaSupportCache(),
      )(requestMessages, targetMinutes = null)

    assertTrue(result is StructuredWorkoutResult.Success, result.toString())
    assertEquals(listOf(8192, 8192), client.sent.map { it.maxTokens })
    assertTrue(client.sent[0].withResponseFormat)
    assertFalse(client.sent[1].withResponseFormat)
    assertEquals(JsonObject(emptyMap()), client.sent[1].schema)
  }

  @Test
  fun `structured repair after an invalid answer sends 8192 tokens`() = runTest {
    val client =
      RecordingChatClient(
        answer("""{"title":"only a title"}"""),
        answer(sessionPlanJson()),
      )

    val result =
      StructuredWorkoutRequest(client, sessionValidator, schemaSupport = SchemaSupportCache())(
        requestMessages,
        targetMinutes = null,
      )

    assertTrue(result is StructuredWorkoutResult.Success, result.toString())
    assertEquals(listOf(8192, 8192), client.sent.map { it.maxTokens })
    assertEquals(requestMessages, client.sent[0].messages)
    assertEquals(2, client.sent[1].messages.size - requestMessages.size)
  }

  @Test
  fun `debrief sends 8192 tokens`() = runTest {
    val client = RecordingChatClient(answer(Json.encodeToString(completeResult())))

    val outcome =
      DebriefRequest(client, PRIMARY_BASE_URL, schemaSupport = SchemaSupportCache())(
        debriefInput(DebriefExchange("Done.")),
      )

    assertTrue(outcome is DebriefOutcome.Success, outcome.toString())
    val request = client.sent.single()
    assertEquals(8192, request.maxTokens)
    assertEquals("debrief", request.schemaName)
    assertTrue(request.withResponseFormat)
  }

  @Test
  fun `debrief fallback and repair send 8192 tokens`() = runTest {
    val fallback =
      RecordingChatClient(
        AiResult.Failure(AiError.Http(400, "response_format is not supported")),
        answer(
          """
          ```json
          ${Json.encodeToString(completeResult())}
          ```
          """
            .trimIndent(),
        ),
      )
    val fallbackOutcome =
      DebriefRequest(fallback, FALLBACK_BASE_URL, FALLBACK_MODEL, SchemaSupportCache())(
        debriefInput(DebriefExchange("Done.")),
      )
    assertTrue(fallbackOutcome is DebriefOutcome.Success, fallbackOutcome.toString())
    assertEquals(listOf(8192, 8192), fallback.sent.map { it.maxTokens })
    assertFalse(fallback.sent[1].withResponseFormat)

    val rejected = completeResult().copy(sets = listOf(SetFact(99, 0, 0, true, 8, 60.0)))
    val repair =
      RecordingChatClient(
        answer(Json.encodeToString(rejected)),
        answer(Json.encodeToString(completeResult())),
      )
    val repairOutcome =
      DebriefRequest(repair, schemaSupport = SchemaSupportCache())(
        debriefInput(DebriefExchange("Done.")),
      )
    assertTrue(repairOutcome is DebriefOutcome.Success, repairOutcome.toString())
    assertEquals(listOf(8192, 8192), repair.sent.map { it.maxTokens })
  }

  @Test
  fun `connection check sends 8192 tokens`() = runTest {
    val client = RecordingChatClient(answer("""{"ok": true}"""))

    assertEquals(ConnectionResult.Ok, CheckConnection().check(client))

    val request = client.sent.single()
    assertEquals(8192, request.maxTokens)
    assertEquals("ping", request.schemaName)
    assertEquals(listOf(ChatRole.SYSTEM, ChatRole.USER), request.messages.map { it.role })
  }

  @Test
  fun `connection check fallback sends 8192 tokens`() = runTest {
    val client =
      RecordingChatClient(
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

    assertEquals(listOf(8192, 8192), client.sent.map { it.maxTokens })
    assertTrue(client.sent[0].withResponseFormat)
    assertFalse(client.sent[1].withResponseFormat)
  }

  @Test
  fun `a dropped request sends exactly one request per use case`() = runTest {
    val offline = AiResult.Failure(AiError.Network("synthetic offline"))

    val generation = RecordingChatClient(offline)
    generator(generation).generate(checkin)
    assertEquals(1, generation.sent.size)
    assertEquals(8192, generation.sent.single().maxTokens)

    val record = reworkRecord()
    val rework = RecordingChatClient(offline)
    reworker(rework, record).rework(record.id, "keep it")
    assertEquals(1, rework.sent.size)
    assertEquals(8192, rework.sent.single().maxTokens)

    val debrief = RecordingChatClient(offline)
    DebriefRequest(debrief, schemaSupport = SchemaSupportCache())(
      debriefInput(DebriefExchange("Done.")),
    )
    assertEquals(1, debrief.sent.size)
    assertEquals(8192, debrief.sent.single().maxTokens)

    val check = RecordingChatClient(offline)
    assertTrue(CheckConnection().check(check) is ConnectionResult.Failed)
    assertEquals(1, check.sent.size)
    assertEquals(8192, check.sent.single().maxTokens)
  }

  @Test
  fun `a request retried after a network failure sends the same body and limit`() = runTest {
    val bodies = mutableListOf<JsonObject>()
    val engine = MockEngine { request ->
      bodies += Json.parseToJsonElement(request.body.toByteArray().decodeToString()) as JsonObject
      if (bodies.size == 1) throw IOException("synthetic dropped connection")
      respond(pingCompletionBody, HttpStatusCode.OK, jsonHeaders)
    }
    val client = KtorChatClient(AiConfig(ai.baseUrl, ai.model, KEY), engine) {}

    try {
      assertEquals(ConnectionResult.Ok, CheckConnection().check(client))

      assertEquals(2, bodies.size)
      assertEquals(JsonPrimitive(8192), bodies[0]["max_tokens"])
      assertEquals(JsonPrimitive(8192), bodies[1]["max_tokens"])
      assertEquals(bodies[0], bodies[1])
    } finally {
      client.close()
    }
  }
}
