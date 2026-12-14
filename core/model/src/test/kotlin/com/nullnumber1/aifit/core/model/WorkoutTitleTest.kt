package com.nullnumber1.aifit.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WorkoutTitleTest {

  @Test
  fun `energy fraction is removed from an English title`() {
    assertEquals("Deadlift and Bench", sanitizeWorkoutTitle("Deadlift and Bench 3/5"))
  }

  @Test
  fun `energy fraction is removed from a Russian title`() {
    assertEquals(
      "Становая и жим: сила на усталость",
      sanitizeWorkoutTitle("Становая и жим: сила на усталость 3/5"),
    )
  }

  @Test
  fun `RPE is removed from an English title`() {
    assertEquals("Press Session", sanitizeWorkoutTitle("Press Session RPE 7"))
  }

  @Test
  fun `RPE is removed from a Russian title`() {
    assertEquals("Жим и тяга", sanitizeWorkoutTitle("Жим и тяга RPE 7"))
  }

  @Test
  fun `check-in minutes are removed from an English title`() {
    assertEquals("Hinge, Press and Row", sanitizeWorkoutTitle("Hinge, Press and Row 40 min"))
  }

  @Test
  fun `check-in minutes are removed from a Russian title`() {
    assertEquals("Становая и жим", sanitizeWorkoutTitle("Становая и жим 40 мин"))
  }

  @Test
  fun `a clean English title stays unchanged`() {
    val title = "Hinge, Press and Row-Squat Burner"
    assertEquals(title, sanitizeWorkoutTitle(title))
  }

  @Test
  fun `a clean Russian title stays unchanged`() {
    val title = "Тяга и приседания"
    assertEquals(title, sanitizeWorkoutTitle(title))
  }

  @Test
  fun `a value at the start leaves a usable title`() {
    assertEquals("Split Workout", sanitizeWorkoutTitle("40 min Split Workout"))
  }

  @Test
  fun `a title made only of a check-in value becomes blank for the validator`() {
    assertTrue(sanitizeWorkoutTitle("3/5").isBlank())
  }
}
