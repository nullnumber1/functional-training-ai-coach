package com.nullnumber1.aifit.core.ai.debrief

import com.nullnumber1.aifit.core.ai.client.AiResult
import com.nullnumber1.aifit.core.ai.client.ChatClient
import com.nullnumber1.aifit.core.ai.client.ChatCompletion
import com.nullnumber1.aifit.core.ai.client.ChatMessage
import com.nullnumber1.aifit.core.ai.client.Usage
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.model.history.FactSource
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject

private class RecordingClient(private val content: String) : ChatClient {
  val requests = mutableListOf<List<ChatMessage>>()

  override suspend fun complete(
    messages: List<ChatMessage>,
    schema: JsonObject,
    schemaName: String,
    maxTokens: Int,
  ): AiResult<ChatCompletion> {
    requests += messages
    return AiResult.Success(ChatCompletion(content, Usage(10, 20), "stop"))
  }

  override fun errorDetail(text: String): String = text

  override fun close() = Unit
}

private fun ownerInput(): DebriefInput =
  DebriefInput(
    plan = OwnerDebriefSample.plan,
    exchange = OwnerDebriefSample.exchange,
    metconDrafts = OwnerDebriefSample.timerDrafts,
    language = TextLanguage.RU,
  )

/** Mirrors the repository, which stamps the debrief source on every written fact (F19). */
private fun List<SetLog>.asSavedSetLogs(): List<SetLog> = map {
  it.copy(source = FactSource.Debrief)
}

private fun List<MetconResult>.asSavedMetconResults(): List<MetconResult> = map {
  it.copy(source = FactSource.Debrief)
}

class OwnerDebriefSampleTest {

  @Test
  fun `recorded owner answer maps to the saved set logs and AMRAP score`() = runTest {
    val client = RecordingClient(OwnerDebriefSample.modelAnswerJson)

    val outcome = assertIs<DebriefOutcome.Success>(DebriefRequest(client)(ownerInput()))

    val saved = OwnerDebriefSample.saved
    val facts = outcome.result.toFacts(OwnerDebriefSample.plan)
    assertEquals(saved.setLogs, facts.setLogs.asSavedSetLogs())
    assertEquals(saved.metconResults, facts.metconResults.asSavedMetconResults())
    assertEquals(14, saved.metconResults.single().rounds)
    assertEquals(FactSource.Debrief, saved.metconResults.single().source)
  }

  @Test
  fun `saved owner debrief carries effort eight and four block ratings`() {
    val saved = OwnerDebriefSample.saved

    assertEquals(8, saved.effort)
    assertEquals(OwnerDebriefSample.plan.blocks.indices.toSet(), saved.blockRatings.keys)
    assertEquals(
      mapOf(
        0 to BlockRating.Easy,
        1 to BlockRating.Ok,
        2 to BlockRating.Hard,
        3 to BlockRating.Easy,
      ),
      saved.blockRatings,
    )
  }

  @Test
  fun `owner request carries the plan, no timer drafts and the text unchanged`() = runTest {
    val client = RecordingClient(OwnerDebriefSample.modelAnswerJson)

    DebriefRequest(client)(ownerInput())

    val request = client.requests.single().last().content
    OwnerDebriefSample.plan.blocks.forEachIndexed { blockIndex, block ->
      assertTrue("Block $blockIndex: ${block.kind.name} ${block.format.name}" in request, request)
      block.items.forEachIndexed { itemIndex, item ->
        assertTrue("Item $itemIndex: \"${item.exerciseId}\"" in request, request)
      }
    }
    assertTrue("## Timer drafts\nNone." in request, request)
    assertTrue("Debrief: ${OwnerDebriefSample.text}" in request, request)
  }
}
