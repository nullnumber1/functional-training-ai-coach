package com.nullnumber1.aifit.core.model.history

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class FeedbackTest {

  private val json = Json

  @Test
  fun `round trip keeps effort note and block ratings`() {
    val feedback = Feedback(8, "hard finish", mapOf(0 to BlockRating.Easy, 2 to BlockRating.Hard))

    val encoded = json.encodeToString(feedback)

    assertEquals(feedback, json.decodeFromString<Feedback>(encoded))
  }

  @Test
  fun `follow-up turns round trip and old feedback without them still decodes`() {
    val turns = listOf(FollowUpTurn("How much weight?", "20 kg"), FollowUpTurn("Any pain?", "No"))
    val feedback = Feedback(8, "hard finish", emptyMap(), turns)

    val encoded = json.encodeToString(feedback)

    assertEquals(feedback, json.decodeFromString<Feedback>(encoded))
    val encodedTurns = Json.parseToJsonElement(encoded).jsonObject.getValue("follow_up").jsonArray
    assertEquals(
      listOf("How much weight?" to "20 kg", "Any pain?" to "No"),
      encodedTurns.map {
        it.jsonObject.getValue("question").jsonPrimitive.content to
          it.jsonObject.getValue("answer").jsonPrimitive.content
      },
    )
    val legacy = """{"effort":8,"how_it_went":"hard finish","block_ratings":[]}"""
    assertTrue(json.decodeFromString<Feedback>(legacy).followUp.isEmpty())
  }

  @Test
  fun `ratings are encoded as an array of pairs sorted by block index`() {
    val feedback = Feedback(7, null, mapOf(3 to BlockRating.Ok, 1 to BlockRating.Easy))
    val encoded = json.encodeToString(feedback)
    val ratings = Json.parseToJsonElement(encoded).jsonObject.getValue("block_ratings").jsonArray

    assertEquals(2, ratings.size)
    assertEquals(1, ratings[0].jsonObject.getValue("index").jsonPrimitive.content.toInt())
    assertEquals("easy", ratings[0].jsonObject.getValue("rating").jsonPrimitive.content)
    assertEquals(3, ratings[1].jsonObject.getValue("index").jsonPrimitive.content.toInt())
    assertEquals("ok", ratings[1].jsonObject.getValue("rating").jsonPrimitive.content)
  }

  @Test
  fun `block rating serial names are lowercase`() {
    assertEquals(
      listOf("easy", "ok", "hard"),
      BlockRating.entries.map {
        Json.parseToJsonElement(json.encodeToString(it)).jsonPrimitive.content
      },
    )
  }

  @Test
  fun `effort outside the allowed range is rejected with a clear message`() {
    val tooHigh = assertFailsWith<IllegalArgumentException> { Feedback(11, null, emptyMap()) }
    assertTrue("effort" in tooHigh.message.orEmpty())
    assertTrue("1..10" in tooHigh.message.orEmpty())
    assertFailsWith<IllegalArgumentException> { Feedback(0, null, emptyMap()) }
  }

  @Test
  fun `effort accepts both limits one step inside the rejected values`() {
    assertEquals(1, Feedback(1, null, emptyMap()).effort)
    assertEquals(10, Feedback(10, null, emptyMap()).effort)

    val tooLow = assertFailsWith<IllegalArgumentException> { Feedback(0, null, emptyMap()) }
    assertEquals("Feedback.effort must be in 1..10, got 0", tooLow.message)
    val tooHigh = assertFailsWith<IllegalArgumentException> { Feedback(11, null, emptyMap()) }
    assertEquals("Feedback.effort must be in 1..10, got 11", tooHigh.message)
  }

  @Test
  fun `duplicate block rating indices are rejected on decode`() {
    val encoded =
      """
      {"effort":8,"how_it_went":null,"block_ratings":[
        {"index":0,"rating":"easy"},{"index":0,"rating":"hard"}
      ]}
      """
        .trimIndent()

    val failure =
      assertFailsWith<IllegalArgumentException> { json.decodeFromString<Feedback>(encoded) }
    assertTrue("Duplicate" in failure.message.orEmpty())
    assertTrue("0" in failure.message.orEmpty())
  }

  @Test
  fun `negative block rating index is rejected on decode`() {
    val encoded =
      """{"effort":8,"how_it_went":null,"block_ratings":[{"index":-1,"rating":"easy"}]}"""

    val failure =
      assertFailsWith<IllegalArgumentException> { json.decodeFromString<Feedback>(encoded) }
    assertTrue("non-negative" in failure.message.orEmpty())
    assertTrue("-1" in failure.message.orEmpty())
  }
}
