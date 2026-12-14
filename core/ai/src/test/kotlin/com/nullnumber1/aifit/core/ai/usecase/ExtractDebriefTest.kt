package com.nullnumber1.aifit.core.ai.usecase

import com.nullnumber1.aifit.core.ai.client.AiError
import com.nullnumber1.aifit.core.ai.client.AiResult
import com.nullnumber1.aifit.core.ai.client.ChatClient
import com.nullnumber1.aifit.core.ai.client.ChatCompletion
import com.nullnumber1.aifit.core.ai.client.ChatMessage
import com.nullnumber1.aifit.core.ai.client.Usage
import com.nullnumber1.aifit.core.ai.debrief.DebriefExchange
import com.nullnumber1.aifit.core.ai.debrief.DebriefResult
import com.nullnumber1.aifit.core.ai.debrief.MissingField
import com.nullnumber1.aifit.core.ai.debrief.SetFact
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

private class AnsweringClient(private val content: String) : ChatClient {
  override suspend fun complete(
    messages: List<ChatMessage>,
    schema: JsonObject,
    schemaName: String,
    maxTokens: Int,
  ): AiResult<ChatCompletion> = AiResult.Success(ChatCompletion(content, Usage(10, 20), "stop"))

  override fun close() = Unit
}

private class FailingClient : ChatClient {
  override suspend fun complete(
    messages: List<ChatMessage>,
    schema: JsonObject,
    schemaName: String,
    maxTokens: Int,
  ): AiResult<ChatCompletion> = AiResult.Failure(AiError.Network("synthetic network failure"))

  override fun close() = Unit
}

private val plan =
  WorkoutPlan(
    "Synthetic session",
    "Synthetic rationale.",
    40,
    listOf(
      Block(
        BlockKind.Strength,
        BlockFormat.Sets,
        TimerSpec(null, null, null, null, null, null),
        listOf(
          Item("synthetic_squat", null, 1, 8, null, null, null, Load(null, 8.0, null), null, null),
        ),
        null,
      ),
    ),
  )

private fun factory(client: ChatClient, key: String? = KEY) =
  ExtractDebriefFactory(FakeSettings(ai, key), ChatClientProvider { client })

class ExtractDebriefTest {
  @Test
  fun `a complete answer becomes facts with no question`() = runTest {
    val answer =
      DebriefResult(
        sets = listOf(SetFact(0, 0, 0, true, reps = 6, kg = 62.5)),
      )
    val runner = factory(AnsweringClient(Json.encodeToString(answer))).create(plan)

    val outcome = runner(DebriefExchange("One hard set at 62.5 kg."))

    assertTrue(outcome is DebriefExtraction.Extracted, outcome.toString())
    assertEquals(null, outcome.question)
    assertEquals(62.5, outcome.facts.setLogs.single().kg)
    assertEquals(6, outcome.facts.setLogs.single().reps)
  }

  @Test
  fun `a partial answer keeps question and missing fields`() = runTest {
    val answer =
      DebriefResult(
        sets = listOf(SetFact(0, 0, 0, true)),
        question = "How much weight did you use?",
        missing = listOf(MissingField(0, 0, 0, "kg")),
      )
    val runner = factory(AnsweringClient(Json.encodeToString(answer))).create(plan)

    val outcome = runner(DebriefExchange("One set done."))

    assertTrue(outcome is DebriefExtraction.Extracted, outcome.toString())
    assertEquals("How much weight did you use?", outcome.question)
    assertEquals("kg", outcome.missing.single().field)
  }

  @Test
  fun `no key goes straight to pending`() = runTest {
    val runner = factory(AnsweringClient("{}"), key = null).create(plan)

    assertEquals(
      DebriefExtraction.NotConfigured,
      runner(DebriefExchange("Done.")),
    )
  }

  @Test
  fun `a provider failure is reported without a question`() = runTest {
    val runner = factory(FailingClient()).create(plan)

    val outcome = runner(DebriefExchange("Done."))

    assertEquals(
      DebriefExtraction.Failed(AiFailureKind.Offline),
      outcome,
    )
  }
}
