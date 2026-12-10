package com.nullnumber1.aifit.core.data.catalog

import com.nullnumber1.aifit.core.model.ExerciseId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CustomExerciseIdsTest {

  @Test
  fun `slug keeps latin letters and digits, folds cases and collapses other runs`() {
    assertEquals("sled_push_2", CustomExerciseIds.slug("SLED  Push!! 2"))
    assertEquals("2_b", CustomExerciseIds.slug("__Привет 2_B__"))
    assertEquals("exercise", CustomExerciseIds.slug("!!!"))
  }

  @Test
  fun `unique appends suffixes while the id is taken`() {
    assertEquals("custom_air_squat", CustomExerciseIds.unique("Air Squat", emptySet()))
    assertEquals(
      "custom_air_squat_3",
      CustomExerciseIds.unique("Air Squat", setOf("custom_air_squat", "custom_air_squat_2")),
    )
  }

  @Test
  fun `generated ids always keep the reserved prefix`() {
    listOf("Air Squat", "!!!", "Asset Wall Ball").forEach { name ->
      val id = CustomExerciseIds.unique(name, setOf("custom_${CustomExerciseIds.slug(name)}"))
      assertTrue(ExerciseId(id).isCustom(), "Not a custom id: $id")
    }
  }
}
