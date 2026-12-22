package com.nullnumber1.aifit.features.workout.edit

import com.nullnumber1.aifit.core.model.MovementPattern
import kotlin.test.Test
import kotlin.test.assertEquals

class ExercisePickerSheetTest {
  private val options =
    listOf(
      ExerciseOption("squat", "Back Squat", MovementPattern.Squat),
      ExerciseOption("deadlift", "Romanian Deadlift", MovementPattern.Hinge),
      ExerciseOption("press", "Bench Press", MovementPattern.PushHorizontal),
    )

  @Test
  fun `empty query keeps all options`() {
    assertEquals(options, filterOptions(options, ""))
    assertEquals(options, filterOptions(options, "   "))
  }

  @Test
  fun `search ignores case and matches a substring`() {
    assertEquals(listOf(options[0]), filterOptions(options, "squ"))
    assertEquals(listOf(options[0]), filterOptions(options, "SQUAT"))
    assertEquals(listOf(options[2]), filterOptions(options, "benCH"))
  }

  @Test
  fun `search trims whitespace and returns empty list on no match`() {
    assertEquals(listOf(options[0]), filterOptions(options, "  back squat  "))
    assertEquals(emptyList(), filterOptions(options, "kettlebell"))
  }

  @Test
  fun `search matches the shown name and the English name`() {
    val pullUp = ExerciseOption("pull-up", "Подтягивание", MovementPattern.PullVertical, "Pull-up")

    assertEquals(listOf(pullUp), filterOptions(listOf(pullUp), "ПОДТЯГ"))
    assertEquals(listOf(pullUp), filterOptions(listOf(pullUp), "pull"))
    assertEquals(emptyList(), filterOptions(listOf(pullUp), "squat"))
  }
}
