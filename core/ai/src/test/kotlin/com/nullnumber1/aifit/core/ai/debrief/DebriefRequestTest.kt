package com.nullnumber1.aifit.core.ai.debrief

import com.nullnumber1.aifit.core.ai.client.AiError
import com.nullnumber1.aifit.core.ai.client.AiResult
import com.nullnumber1.aifit.core.ai.client.ChatClient
import com.nullnumber1.aifit.core.ai.client.ChatCompletion
import com.nullnumber1.aifit.core.ai.client.ChatMessage
import com.nullnumber1.aifit.core.ai.client.ChatRole
import com.nullnumber1.aifit.core.ai.client.Usage
import com.nullnumber1.aifit.core.ai.client.scrubAndTruncate
import com.nullnumber1.aifit.core.ai.structured.SCHEMA_IN_PROMPT
import com.nullnumber1.aifit.core.ai.structured.SchemaSupportCache
import com.nullnumber1.aifit.core.ai.structured.StructuredFailureReason
import com.nullnumber1.aifit.core.model.JsonSchema
import com.nullnumber1.aifit.core.model.SchemaDialect
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.history.MetconResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

private const val ANTHROPIC_BASE_URL = "https://api.anthropic.com/v1/"
private const val OPENAI_BASE_URL = "https://api.openai.com/v1/"
private const val FALLBACK_BASE_URL = "https://fallback.example/v1/"
private val usage = Usage(promptTokens = 10, completionTokens = 20)

private data class Call(
  val messages: List<ChatMessage>,
  val schema: JsonObject,
  val schemaName: String,
  val maxTokens: Int,
  val withResponseFormat: Boolean = true,
)

private class FakeChatClient(vararg answers: AiResult<ChatCompletion>) : ChatClient {
  val calls = mutableListOf<Call>()
  private val queued = answers.toMutableList()

  override suspend fun complete(
    messages: List<ChatMessage>,
    schema: JsonObject,
    schemaName: String,
    maxTokens: Int,
  ): AiResult<ChatCompletion> {
    check(queued.isNotEmpty()) { "unexpected extra client call" }
    calls += Call(messages, schema, schemaName, maxTokens)
    return queued.removeAt(0)
  }

  override suspend fun completeText(
    messages: List<ChatMessage>,
    maxTokens: Int,
  ): AiResult<ChatCompletion> {
    check(queued.isNotEmpty()) { "unexpected extra client call" }
    calls += Call(messages, JsonObject(emptyMap()), "text", maxTokens, false)
    return queued.removeAt(0)
  }

  override fun errorDetail(text: String): String = scrubAndTruncate(text, "")

  override fun close() = Unit
}

private fun answer(content: String) = AiResult.Success(ChatCompletion(content, usage, "stop"))

private fun json(result: DebriefResult): String = Json.encodeToString(result)

private fun added(call: Call) = call.messages.drop(2)

class DebriefRequestTest {

  @Test
  fun `full debrief in one turn needs no question`() = runTest {
    val modelAnswer = completeResult().copy(question = "Do you need advice on the next session?")
    val client = FakeChatClient(answer(json(modelAnswer)))

    val result =
      DebriefRequest(client, ANTHROPIC_BASE_URL)(debriefInput(DebriefExchange("All done.")))

    assertTrue(result is DebriefOutcome.Success, result.toString())
    assertEquals(completeResult(), result.result)
    assertEquals(null, result.result.question)
    assertEquals(1, result.attempts)
    assertEquals(usage, result.usage)
    val call = client.calls.single()
    assertEquals("debrief", call.schemaName)
    assertEquals(4096, call.maxTokens)
    assertEquals(JsonSchema.of(DebriefResult.serializer(), SchemaDialect.Anthropic), call.schema)
    val system = call.messages.first().content
    assertTrue("Extract only what the user stated or clearly implied" in system)
    assertTrue("Write the question in Russian." in system)
    val user = call.messages.last().content
    assertTrue("Block 0: Strength Sets" in user, user)
    assertTrue("Item 0: \"Жим штанги лёжа средним хватом\"" in user, user)
    assertTrue("Set 2: planned reps=8 kg=60.0" in user, user)
    assertTrue("Timer drafts" in user && "cappedOut=false" in user)
    assertTrue("Elapsed time: 870s" in user)
  }

  @Test
  fun `partial debrief asks about the missing exercise and the answer completes it`() = runTest {
    val question = "Сколько повторений и вес в последнем подходе жима штанги лёжа средним хватом?"
    val partial =
      completeResult()
        .copy(
          sets = completeResult().sets.filterNot { it.itemIndex == 0 && it.setIndex == 2 },
          missing = listOf(MissingField(0, 0, 2, "reps"), MissingField(0, 0, 2, "kg")),
          question = question,
        )
    val client = FakeChatClient(answer(json(partial)), answer(json(completeResult())))
    val request = DebriefRequest(client, ANTHROPIC_BASE_URL)

    val first = request(debriefInput(DebriefExchange("Всё по плану, кроме жима.")))

    assertTrue(first is DebriefOutcome.Success, first.toString())
    assertEquals(
      listOf(MissingField(0, 0, 2, "reps"), MissingField(0, 0, 2, "kg")),
      first.result.missing,
    )
    assertEquals(question, first.result.question)
    assertTrue("жима штанги лёжа средним хватом" in question)

    val second =
      request(
        debriefInput(
          DebriefExchange(
            "Всё по плану, кроме жима.",
            listOf(DebriefTurn(question, "8 повторений, 60 кг")),
          ),
        ),
      )

    assertTrue(second is DebriefOutcome.Success, second.toString())
    assertEquals(completeResult(), second.result)
    assertEquals(null, second.result.question)
    assertEquals(2, client.calls.size)
    val secondUser = client.calls[1].messages.last().content
    assertTrue(question in secondUser, secondUser)
    assertTrue("Answer: 8 повторений, 60 кг" in secondUser, secondUser)
  }

  @Test
  fun `all as planned except the last bench set is four reps`() = runTest {
    val result =
      completeResult()
        .copy(
          sets =
            completeResult().sets.map {
              if (it.itemIndex == 0 && it.setIndex == 2) it.copy(reps = 4) else it
            },
        )
    val client = FakeChatClient(answer(json(result)))

    val outcome =
      DebriefRequest(client)(
        debriefInput(
          DebriefExchange("Всё как запланировано, кроме последнего подхода жима — 4 повторения."),
        ),
      )

    assertTrue(outcome is DebriefOutcome.Success, outcome.toString())
    assertEquals(4, outcome.result.sets.single { it.itemIndex == 0 && it.setIndex == 2 }.reps)
    assertEquals(8, outcome.result.sets.single { it.itemIndex == 0 && it.setIndex == 1 }.reps)
    assertEquals(10, outcome.result.sets.first { it.itemIndex == 1 }.reps)
    assertEquals(5, outcome.result.blocks.single().rounds)
  }

  @Test
  fun `question language follows the UI language`() = runTest {
    val result =
      completeResult().copy(missing = listOf(MissingField(0, 0, 2, "reps")), question = "?")
    for ((language, expected) in
      listOf(TextLanguage.RU to "Russian", TextLanguage.EN to "English")) {
      val client = FakeChatClient(answer(json(result)))
      val outcome = DebriefRequest(client)(debriefInput(DebriefExchange("Done."), language))

      assertTrue(outcome is DebriefOutcome.Success, outcome.toString())
      assertTrue(
        "Write the question in $expected." in client.calls.single().messages.first().content,
      )
    }
  }

  @Test
  fun `turn cap forbids a question and keeps unknown fields missing`() = runTest {
    val turns = List(MAX_FOLLOW_UPS) { DebriefTurn("How many reps?", "Not sure") }
    val result =
      completeResult()
        .copy(
          sets =
            completeResult().sets.map {
              if (it.itemIndex == 0 && it.setIndex == 2) it.copy(reps = null) else it
            },
          missing = listOf(MissingField(0, 0, 2, "reps")),
          question = "Any advice for the next workout?",
        )
    val client = FakeChatClient(answer(json(result)))

    val outcome = DebriefRequest(client)(debriefInput(DebriefExchange("Done.", turns)))

    assertTrue(outcome is DebriefOutcome.Success, outcome.toString())
    assertEquals(null, outcome.result.question)
    assertEquals(listOf(MissingField(0, 0, 2, "reps")), outcome.result.missing)
    val call = client.calls.single()
    assertTrue(NO_QUESTION_INSTRUCTION in call.messages.first().content)
    assertTrue(NO_QUESTION_INSTRUCTION in call.messages.last().content)
  }

  @Test
  fun `automatic extraction forbids a question and keeps unknown fields missing`() = runTest {
    val result =
      completeResult()
        .copy(
          sets =
            completeResult().sets.map {
              if (it.itemIndex == 0 && it.setIndex == 2) it.copy(reps = null) else it
            },
          missing = listOf(MissingField(0, 0, 2, "reps")),
          question = "How many reps did you do?",
        )
    val client = FakeChatClient(answer(json(result)))

    val outcome =
      DebriefRequest(client, ANTHROPIC_BASE_URL)(debriefInput(DebriefExchange("Done.")), true)

    assertTrue(outcome is DebriefOutcome.Success, outcome.toString())
    assertEquals(null, outcome.result.question)
    assertEquals(listOf(MissingField(0, 0, 2, "reps")), outcome.result.missing)
    val call = client.calls.single()
    assertTrue(NO_QUESTION_INSTRUCTION in call.messages.first().content)
    assertTrue(NO_QUESTION_INSTRUCTION in call.messages.last().content)
  }

  @Test
  fun `invalid plan index is repaired on the second attempt`() = runTest {
    val rejected = completeResult().copy(sets = listOf(SetFact(99, 0, 0, true, 8, 60.0)))
    val client = FakeChatClient(answer(json(rejected)), answer(json(completeResult())))

    val outcome = DebriefRequest(client)(debriefInput(DebriefExchange("Done.")))

    assertTrue(outcome is DebriefOutcome.Success, outcome.toString())
    assertEquals(completeResult(), outcome.result)
    assertEquals(2, outcome.attempts)
    val repair = added(client.calls[1])
    assertEquals(ChatMessage(ChatRole.ASSISTANT, json(rejected)), repair[0])
    assertTrue("unknown block 99" in repair[1].content, repair[1].content)
  }

  @Test
  fun `out of range numbers go to the repair retry`() = runTest {
    val rejected =
      completeResult().copy(sets = listOf(SetFact(0, 0, 0, true, reps = 9999, kg = 60.0)))
    val client = FakeChatClient(answer(json(rejected)), answer(json(completeResult())))

    val outcome = DebriefRequest(client)(debriefInput(DebriefExchange("Done.")))

    assertTrue(outcome is DebriefOutcome.Success, outcome.toString())
    assertEquals(2, outcome.attempts)
    assertTrue("reps must be between 0 and 500" in added(client.calls[1])[1].content)
  }

  @Test
  fun `stated kg is kept while facts for absent fields are dropped`() = runTest {
    val result =
      completeResult()
        .copy(
          sets =
            completeResult().sets.map {
              if (it.itemIndex == 1 && it.setIndex == 0) it.copy(kg = 50.0) else it
            },
          blocks = completeResult().blocks + BlockFact(0, rounds = 4),
          runs = completeResult().runs + RunFact(0, 0, distanceM = 100.0),
        )
    val client = FakeChatClient(answer(json(result)))

    val outcome = DebriefRequest(client)(debriefInput(DebriefExchange("Done.")))

    assertTrue(outcome is DebriefOutcome.Success, outcome.toString())
    assertEquals(50.0, outcome.result.sets.first { it.itemIndex == 1 }.kg)
    assertEquals(listOf(1), outcome.result.blocks.map { it.blockIndex })
    assertEquals(listOf(2), outcome.result.runs.map { it.blockIndex })
  }

  @Test
  fun `retries are exhausted when the bad index never changes`() = runTest {
    val rejected = completeResult().copy(sets = listOf(SetFact(99, 0, 0, true, 8, 60.0)))
    val client =
      FakeChatClient(answer(json(rejected)), answer(json(rejected)), answer(json(rejected)))

    val outcome = DebriefRequest(client)(debriefInput(DebriefExchange("Done.")))

    assertTrue(outcome is DebriefOutcome.Failure, outcome.toString())
    assertEquals(StructuredFailureReason.RetriesExhausted, outcome.reason)
    assertEquals(3, outcome.attempts)
    assertEquals(3, client.calls.size)
    assertTrue("unknown block 99" in outcome.errors.single())
  }

  @Test
  fun `schema rejection falls back to the schema in the prompt`() = runTest {
    val fenced =
      """```json
${json(completeResult())}
```"""
    val client =
      FakeChatClient(
        AiResult.Failure(AiError.Http(400, "response_format is not supported")),
        answer(fenced),
      )
    val request = DebriefRequest(client, FALLBACK_BASE_URL, "fallback-model", SchemaSupportCache())

    val outcome = request(debriefInput(DebriefExchange("Done.")))

    assertTrue(outcome is DebriefOutcome.Success, outcome.toString())
    assertEquals(completeResult(), outcome.result)
    assertEquals(2, client.calls.size)
    assertTrue(client.calls[0].withResponseFormat)
    assertFalse(client.calls[1].withResponseFormat)
    val lastUser = client.calls[1].messages.last()
    assertTrue(SCHEMA_IN_PROMPT in lastUser.content)
    assertTrue(
      lastUser.content.endsWith(
        JsonSchema.of(DebriefResult.serializer(), SchemaDialect.OpenAiStrict).toString(),
      ),
    )
  }

  @Test
  fun `other base urls send the openai strict schema`() = runTest {
    val client = FakeChatClient(answer(json(completeResult())))

    DebriefRequest(client, OPENAI_BASE_URL)(debriefInput(DebriefExchange("Done.")))

    assertEquals(
      JsonSchema.of(DebriefResult.serializer(), SchemaDialect.OpenAiStrict),
      client.calls.single().schema,
    )
  }

  @Test
  fun `client error fails without a repair attempt`() = runTest {
    val client = FakeChatClient(AiResult.Failure(AiError.Timeout))

    val outcome = DebriefRequest(client)(debriefInput(DebriefExchange("Done.")))

    assertTrue(outcome is DebriefOutcome.Failure, outcome.toString())
    assertEquals(StructuredFailureReason.ClientError(AiError.Timeout), outcome.reason)
    assertEquals(1, outcome.attempts)
    assertEquals(1, client.calls.size)
  }

  @Test
  fun `stated kg on an RPE loaded set is kept and the RPE dose is in the prompt`() = runTest {
    val result =
      DebriefResult(
        sets =
          listOf(
            SetFact(0, 0, 0, true, reps = 5, kg = 100.0),
            SetFact(0, 0, 1, true, reps = 5, kg = 100.0),
          ),
      )
    val client = FakeChatClient(answer(json(result)))

    val outcome =
      DebriefRequest(client)(rpeInput(DebriefExchange("Приседал по 100 кг в обоих подходах.")))

    assertTrue(outcome is DebriefOutcome.Success, outcome.toString())
    assertEquals(listOf(100.0, 100.0), outcome.result.sets.map { it.kg })
    assertEquals(emptyList<MissingField>(), outcome.result.missing)
    val user = client.calls.single().messages.last().content
    assertTrue("rpe=8.0" in user, user)
    assertTrue("Set 1: planned reps=5 rpe=8.0" in user, user)
  }

  @Test
  fun `RPE load without a stated kg is missing and asked for`() = runTest {
    val result =
      DebriefResult(
        sets = listOf(SetFact(0, 0, 0, true, reps = 5), SetFact(0, 0, 1, true, reps = 5)),
        question = "Какой вес был в приседаниях со штангой на плечах?",
      )
    val client = FakeChatClient(answer(json(result)))

    val outcome = DebriefRequest(client)(rpeInput(DebriefExchange("Приседания по 5 повторений.")))

    assertTrue(outcome is DebriefOutcome.Success, outcome.toString())
    assertEquals(
      listOf(MissingField(0, 0, 0, "kg"), MissingField(0, 0, 1, "kg")),
      outcome.result.missing,
    )
    assertEquals("Какой вес был в приседаниях со штангой на плечах?", outcome.result.question)
  }

  @Test
  fun `missing references are dropped when inapplicable or already answered`() = runTest {
    val result =
      completeResult()
        .copy(
          sets =
            completeResult().sets.map {
              if (it.itemIndex == 0 && it.setIndex == 2) it.copy(reps = null) else it
            },
          missing =
            listOf(
              MissingField(0, 1, 0, "kg"),
              MissingField(0, 0, 0, "reps"),
              MissingField(0, 0, 2, "kg"),
              MissingField(0, null, null, "rounds"),
              MissingField(0, 0, 2, "reps"),
            ),
          question = "Сколько повторений в последнем подходе жима?",
        )
    val client = FakeChatClient(answer(json(result)))

    val outcome = DebriefRequest(client)(debriefInput(DebriefExchange("Done.")))

    assertTrue(outcome is DebriefOutcome.Success, outcome.toString())
    assertEquals(listOf(MissingField(0, 0, 2, "reps")), outcome.result.missing)
    assertEquals("Сколько повторений в последнем подходе жима?", outcome.result.question)
  }

  @Test
  fun `duplicate facts are rejected into the repair retry`() = runTest {
    val rejected =
      completeResult().copy(sets = completeResult().sets + SetFact(0, 0, 0, true, 8, 60.0))
    val client = FakeChatClient(answer(json(rejected)), answer(json(completeResult())))

    val outcome = DebriefRequest(client)(debriefInput(DebriefExchange("Done.")))

    assertTrue(outcome is DebriefOutcome.Success, outcome.toString())
    assertEquals(2, outcome.attempts)
    assertTrue("duplicate set fact for block 0 item 0 set 0" in added(client.calls[1])[1].content)
  }

  @Test
  fun `run fact on a timed non-run item is dropped`() = runTest {
    val client =
      FakeChatClient(answer(json(DebriefResult(runs = listOf(RunFact(0, 0, distanceM = 100.0))))))

    val outcome = DebriefRequest(client)(plankInput(DebriefExchange("Планка 60 секунд.")))

    assertTrue(outcome is DebriefOutcome.Success, outcome.toString())
    assertEquals(emptyList<RunFact>(), outcome.result.runs)
  }

  @Test
  fun `drafts with no measured fields omit null values`() = runTest {
    val input =
      debriefInput(DebriefExchange("Done."))
        .copy(
          metconDrafts = listOf(MetconResult(1, null, null, null, false)),
        )
    val client = FakeChatClient(answer(json(completeResult())))

    DebriefRequest(client)(input)

    val user = client.calls.single().messages.last().content
    assertTrue("Block 1: cappedOut=false" in user, user)
    assertTrue("null" !in user, user)
  }

  @Test
  fun `skipped RPE set does not add a kg question`() = runTest {
    val result =
      DebriefResult(
        sets =
          listOf(
            SetFact(0, 0, 0, true, reps = 5, kg = 100.0),
            SetFact(0, 0, 1, false),
          ),
      )
    val client = FakeChatClient(answer(json(result)))

    val outcome =
      DebriefRequest(client)(rpeInput(DebriefExchange("Один подход сделал, второй пропустил.")))

    assertTrue(outcome is DebriefOutcome.Success, outcome.toString())
    assertEquals(emptyList<MissingField>(), outcome.result.missing)
    assertEquals(null, outcome.result.question)
    assertEquals(1, outcome.attempts)
  }

  @Test
  fun `injected kg reference is named in the repair message`() = runTest {
    val rejected =
      DebriefResult(
        sets =
          listOf(
            SetFact(0, 0, 0, true, reps = 5, kg = 100.0),
            SetFact(0, 0, 1, true, reps = 5),
          ),
      )
    val corrected =
      DebriefResult(
        sets =
          listOf(
            SetFact(0, 0, 0, true, reps = 5, kg = 100.0),
            SetFact(0, 0, 1, true, reps = 5, kg = 100.0),
          ),
      )
    val client = FakeChatClient(answer(json(rejected)), answer(json(corrected)))

    val outcome = DebriefRequest(client)(rpeInput(DebriefExchange("Приседал по 5 повторений.")))

    assertTrue(outcome is DebriefOutcome.Success, outcome.toString())
    assertEquals(2, outcome.attempts)
    val repair = added(client.calls[1])[1]
    assertTrue("kg for block 0 item 0 set 1" in repair.content, repair.content)
  }

  @Test
  fun `timed crunch is not treated as a run`() = runTest {
    val result =
      DebriefResult(
        runs = listOf(RunFact(0, 0, distanceM = 100.0)),
        missing = listOf(MissingField(0, 0, null, "timeSec")),
      )
    val client = FakeChatClient(answer(json(result)))

    val outcome = DebriefRequest(client)(crunchInput(DebriefExchange("Скручивания 60 секунд.")))

    assertTrue(outcome is DebriefOutcome.Success, outcome.toString())
    assertEquals(emptyList<RunFact>(), outcome.result.runs)
    assertEquals(emptyList<MissingField>(), outcome.result.missing)
  }
}
