package com.nullnumber1.aifit.core.model.history

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class WorkoutLogTest {

  private val json = Json

  @Test
  fun `set log round trip keeps indices load and done`() {
    val log = SetLog(1, 0, 2, kg = 42.5, reps = 8, timeSec = null, done = true)

    val encoded = json.encodeToString(log)

    assertEquals(log, json.decodeFromString<SetLog>(encoded))
  }

  @Test
  fun `set log round trip keeps the measured distance`() {
    val log = SetLog(0, 1, 2, null, null, 690, true, 2_100.0)

    val encoded = json.encodeToString(log)

    assertEquals(log, json.decodeFromString<SetLog>(encoded))
  }

  @Test
  fun `metcon result round trip keeps rounds extra reps time and cap`() {
    val result = MetconResult(3, rounds = 5, extraReps = 7, timeSec = null, cappedOut = true)

    val encoded = json.encodeToString(result)

    assertEquals(result, json.decodeFromString<MetconResult>(encoded))
  }

  @Test
  fun `multi word fields use snake case serial names`() {
    val setLog =
      Json.parseToJsonElement(json.encodeToString(SetLog(0, 0, 0, null, null, 30, false)))
        .jsonObject
    val metcon =
      Json.parseToJsonElement(json.encodeToString(MetconResult(0, null, 7, 60, false))).jsonObject

    assertEquals("0", setLog.getValue("block_index").jsonPrimitive.content)
    assertEquals("0", setLog.getValue("item_index").jsonPrimitive.content)
    assertEquals("0", setLog.getValue("set_index").jsonPrimitive.content)
    assertEquals("30", setLog.getValue("time_sec").jsonPrimitive.content)
    assertEquals("7", metcon.getValue("extra_reps").jsonPrimitive.content)
    assertEquals("60", metcon.getValue("time_sec").jsonPrimitive.content)
    assertEquals("false", metcon.getValue("capped_out").jsonPrimitive.content)
  }

  @Test
  fun `negative indices are rejected`() {
    assertFailsWith<IllegalArgumentException> { SetLog(-1, 0, 0, null, 5, null, true) }
    assertFailsWith<IllegalArgumentException> { SetLog(0, -1, 0, null, 5, null, true) }
    assertFailsWith<IllegalArgumentException> { SetLog(0, 0, -1, null, 5, null, true) }
    assertFailsWith<IllegalArgumentException> { MetconResult(-1, 3, null, null, false) }
  }
}
