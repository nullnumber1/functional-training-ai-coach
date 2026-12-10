package com.nullnumber1.aifit.core.data.journal

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class CoachJournalEntryTest {
  private val json = Json

  @Test
  fun `entry round trips with snake case keys`() {
    val entry = CoachJournalEntry("Synthetic summary.", Instant.parse("2026-12-05T09:00:00Z"), 4)

    val encoded = json.encodeToString(entry)
    val fields = Json.parseToJsonElement(encoded).jsonObject

    assertEquals(entry.text, fields.getValue("text").jsonPrimitive.content)
    assertEquals("2026-12-05T09:00:00Z", fields.getValue("created_at").jsonPrimitive.content)
    assertEquals("4", fields.getValue("covered_completed_count").jsonPrimitive.content)
    assertEquals(entry, json.decodeFromString<CoachJournalEntry>(encoded))
  }
}
