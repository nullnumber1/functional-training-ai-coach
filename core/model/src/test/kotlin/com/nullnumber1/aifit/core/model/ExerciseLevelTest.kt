package com.nullnumber1.aifit.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.serialization.json.Json

class ExerciseLevelTest {

  private val withoutLevel =
    """
    {
      "id": "3_4_Sit-Up",
      "name": "Sit-Up",
      "pattern": "core",
      "equipment": ["bodyweight"],
      "primaryMuscles": ["abdominals"],
      "instructions": ["Sit up."],
      "images": []
    }
    """
      .trimIndent()

  @Test
  fun `an exercise without a level field decodes with a null level`() {
    assertNull(Json.decodeFromString<Exercise>(withoutLevel).level)
  }

  @Test
  fun `source level names decode into the model values`() {
    assertEquals(ExerciseLevel.Beginner, decodeWithLevel("beginner").level)
    assertEquals(ExerciseLevel.Intermediate, decodeWithLevel("intermediate").level)
    assertEquals(ExerciseLevel.Expert, decodeWithLevel("expert").level)
  }

  private fun decodeWithLevel(level: String): Exercise =
    Json.decodeFromString(withoutLevel.dropLast(1) + """, "level": "$level"}""")
}
