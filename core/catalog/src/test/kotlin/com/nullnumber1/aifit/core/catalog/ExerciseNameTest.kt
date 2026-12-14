package com.nullnumber1.aifit.core.catalog

import kotlin.test.Test
import kotlin.test.assertEquals

class ExerciseNameTest {

  @Test
  fun `minor words are lowercased after the first word`() {
    assertEquals(
      "Chest and Front of Shoulder Stretch",
      titleCaseExerciseName("Chest And Front Of Shoulder Stretch"),
    )
    assertEquals("Ankle on the Knee", titleCaseExerciseName("Ankle On The Knee"))
    assertEquals("Around the Worlds", titleCaseExerciseName("Around The Worlds"))
    assertEquals("Back Flyes - with Bands", titleCaseExerciseName("Back Flyes - With Bands"))
  }

  @Test
  fun `first word and other words keep their source casing`() {
    assertEquals("On Your Back Quad Stretch", titleCaseExerciseName("On Your Back Quad Stretch"))
    assertEquals("IT Band and Glute Stretch", titleCaseExerciseName("IT Band and Glute Stretch"))
    assertEquals("Push-Up", titleCaseExerciseName("Push-Up"))
  }
}
