package com.nullnumber1.aifit.core.model

import kotlin.test.Test
import kotlin.test.assertEquals

class ExerciseAliasesTest {
  @Test
  fun `a merged id gets the value of the current one and the other entries stay`() {
    val names = mapOf("back_squat" to "Squat", "treadmill_run" to "Run", "plank" to "Plank")

    assertEquals(
      mapOf(
        "back_squat" to "Squat",
        "treadmill_run" to "Run",
        "plank" to "Plank",
        "Running_Treadmill" to "Run",
      ),
      names.withMergedIds(),
    )
  }

  @Test
  fun `a merged id is not added without the current one`() {
    val names = mapOf("back_squat" to "Squat", "plank" to "Plank")

    assertEquals(mapOf("back_squat" to "Squat", "plank" to "Plank"), names.withMergedIds())
  }

  @Test
  fun `an empty map stays empty`() {
    assertEquals(emptyMap<String, String>(), emptyMap<String, String>().withMergedIds())
  }
}
