package com.nullnumber1.aifit.core.data.profile

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class ProfileTest {
  private val json = Json

  @Test
  fun `blank seed is rejected`() {
    listOf("", " ", "\n").forEach { seed ->
      assertFailsWith<IllegalArgumentException> { Profile(seed, 2) }
    }
  }

  @Test
  fun `frequency must be between one and three`() {
    listOf(0, -1, 4).forEach { frequency ->
      assertFailsWith<IllegalArgumentException> { Profile("Synthetic seed.", frequency) }
    }
    assertEquals(1, Profile("Synthetic seed.", 1).frequencyPerWeek)
    assertEquals(3, Profile("Synthetic seed.", 3).frequencyPerWeek)
  }

  @Test
  fun `profile round trips with snake case frequency`() {
    val profile = Profile("Synthetic seed about training.", 2)

    val encoded = json.encodeToString(profile)
    val fields = Json.parseToJsonElement(encoded).jsonObject

    assertEquals(profile.seed, fields.getValue("seed").jsonPrimitive.content)
    assertEquals("2", fields.getValue("frequency_per_week").jsonPrimitive.content)
    assertEquals(profile, json.decodeFromString<Profile>(encoded))
  }
}
