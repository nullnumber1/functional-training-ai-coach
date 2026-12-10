package com.nullnumber1.aifit.core.model.history

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class EditTest {

  private val json = Json

  @Test
  fun `round trip keeps timestamp source feedback text and both plans`() {
    val edit =
      Edit(
        at = Instant.parse("2026-12-05T10:15:30Z"),
        source = EditSource.AiFeedback,
        feedbackText = "shoulder hurts, remove overhead presses",
        before = samplePlan("before"),
        after = samplePlan("after"),
      )

    val encoded = json.encodeToString(edit)

    assertEquals(edit, json.decodeFromString<Edit>(encoded))
  }

  @Test
  fun `timestamp is an ISO string and source uses snake case`() {
    val edit =
      Edit(
        at = Instant.parse("2026-12-05T10:15:30Z"),
        source = EditSource.Manual,
        feedbackText = null,
        before = samplePlan("before"),
        after = samplePlan("after"),
      )
    val decoded = Json.parseToJsonElement(json.encodeToString(edit)).jsonObject

    assertEquals("2026-12-05T10:15:30Z", decoded.getValue("at").jsonPrimitive.content)
    assertEquals("manual", decoded.getValue("source").jsonPrimitive.content)
    assertEquals("manual", json.encodeToString(EditSource.Manual).removeSurrounding("\""))
    assertEquals("ai_feedback", json.encodeToString(EditSource.AiFeedback).removeSurrounding("\""))
  }
}
