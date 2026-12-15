package com.nullnumber1.aifit.core.data.catalog

import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.ExerciseText
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.TextLanguage
import kotlin.test.Test
import kotlin.test.assertEquals

class LocalizedNamesTest {
  private val row =
    Exercise(ExerciseId("row"), "Row (Calories)", MovementPattern.Cardio, listOf(Equipment.Rower))
  private val airSquat =
    Exercise(ExerciseId("squat"), "Air Squat", MovementPattern.Squat, listOf(Equipment.Bodyweight))

  @Test
  fun `a translated name leads and the English name is a separate caption`() {
    val (names, englishNames) =
      localizedNames(
        listOf(row),
        mapOf(
          "row" to
            ExerciseText(
              "Гребля на гребном тренажёре",
              "Row (Calories)",
              emptyList(),
              TextLanguage.RU,
            ),
        ),
      )

    assertEquals("Гребля на гребном тренажёре", names["row"])
    assertEquals("Row (Calories)", englishNames["row"])
  }

  @Test
  fun `English text and a missing translation keep a single name`() {
    val english = localizedNames(listOf(row), mapOf("row" to exerciseTextOf(row.name)))
    assertEquals("Row (Calories)", english.first["row"])
    assertEquals("Row (Calories)", english.second["row"])

    val missing = localizedNames(listOf(airSquat), emptyMap())
    assertEquals("Air Squat", missing.first["squat"])
    assertEquals("Air Squat", missing.second["squat"])
  }

  private fun exerciseTextOf(name: String) = ExerciseText("", name, emptyList(), TextLanguage.EN)
}
