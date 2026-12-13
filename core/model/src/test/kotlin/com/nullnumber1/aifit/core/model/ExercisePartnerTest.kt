package com.nullnumber1.aifit.core.model

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class ExercisePartnerTest {

  private val customMovement =
    """
    {
      "id": "custom_push",
      "name": "Push",
      "pattern": "push_horizontal",
      "equipment": ["bodyweight"]
    }
    """
      .trimIndent()

  @Test
  fun `an absent partner field means a solo exercise`() {
    assertFalse(Json.decodeFromString<Exercise>(customMovement).requiresPartner)
  }

  @Test
  fun `a required partner marker decodes into the boolean flag`() {
    val withPartner = customMovement.dropLast(1) + """, "partner": "required"}"""
    assertTrue(Json.decodeFromString<Exercise>(withPartner).requiresPartner)
  }

  @Test
  fun `a stored solo exercise stays solo after a round trip with defaults encoded`() {
    val json = Json { encodeDefaults = true }
    val exercise = json.decodeFromString<Exercise>(customMovement)
    assertFalse(json.decodeFromString<Exercise>(json.encodeToString(exercise)).requiresPartner)
  }
}
