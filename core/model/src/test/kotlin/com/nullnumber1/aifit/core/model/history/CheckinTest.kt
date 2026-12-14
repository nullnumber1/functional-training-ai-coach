package com.nullnumber1.aifit.core.model.history

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class CheckinTest {

  private val json = Json

  @Test
  fun `round trip keeps minutes energy areas and note`() {
    val checkin = Checkin(60, 4, listOf(BodyArea.LowerBack, BodyArea.Neck), "rack is busy")

    val encoded = json.encodeToString(checkin)

    assertEquals(checkin, json.decodeFromString<Checkin>(encoded))
  }

  @Test
  fun `sore areas use snake case serial names`() {
    val encoded = json.encodeToString(Checkin(40, null, BodyArea.entries, null))
    val areas = Json.parseToJsonElement(encoded).jsonObject.getValue("sore_areas").jsonArray

    assertEquals(
      listOf(
        "shoulders",
        "elbows",
        "wrists",
        "upper_back",
        "lower_back",
        "hips",
        "knees",
        "ankles",
        "neck",
      ),
      areas.map { it.jsonPrimitive.content },
    )
    assertEquals(
      "40",
      Json.parseToJsonElement(encoded).jsonObject.getValue("minutes").jsonPrimitive.content,
    )
  }

  @Test
  fun `old checkin json decodes as a solo session`() {
    val legacy = """{"minutes":40,"energy":4,"sore_areas":["knees"],"note":null}"""

    val decoded = json.decodeFromString<Checkin>(legacy)

    assertEquals(null, decoded.placeId)
    assertEquals(emptySet(), decoded.carried)
    assertFalse(decoded.withPartner)
  }

  @Test
  fun `the partner flag survives a round trip and stays out of solo json`() {
    val solo = Checkin(40, 4, emptyList(), null)
    assertFalse(json.decodeFromString<Checkin>(json.encodeToString(solo)).withPartner)
    assertFalse("with_partner" in json.encodeToString(solo))

    val withPartner = solo.copy(withPartner = true)
    assertTrue("with_partner" in json.encodeToString(withPartner))
    assertEquals(withPartner, json.decodeFromString<Checkin>(json.encodeToString(withPartner)))
  }

  @Test
  fun `energy outside the allowed range is rejected with a clear message`() {
    val tooLow = assertFailsWith<IllegalArgumentException> { Checkin(60, 0, emptyList(), null) }
    assertTrue("energy" in tooLow.message.orEmpty())
    assertTrue("1..5" in tooLow.message.orEmpty())
    assertFailsWith<IllegalArgumentException> { Checkin(60, 6, emptyList(), null) }
  }

  @Test
  fun `minutes other than 40 or 60 are rejected`() {
    assertFailsWith<IllegalArgumentException> { Checkin(45, 3, emptyList(), null) }
  }
}
