package com.nullnumber1.aifit.features.history.acceptance

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFailsWith

/** The check of the Strength hint itself: which texts it accepts and what it calls missing. */
class StrengthHintAssertionsTest {
  @Test
  fun `a hint with all four parts passes in any wording`() {
    listOf(
        "Log the same lift with weight in two workouts to see it here",
        "Two workouts with the same exercise and its weight make a chart",
        "Log the same weighted lift in 2 workouts",
        "Запишите то же упражнение с весом в двух тренировках, чтобы увидеть его здесь",
        "Нужны две тренировки и вес для одного и того же упражнения",
        "Запишите вес того же самого упражнения в\u00A02\u00A0тренировках",
      )
      .forEach(::assertStrengthHintNamesTwoWorkouts)
  }

  @Test
  fun `two workouts alone are not enough`() {
    assertMissing("the same lift, weight", "Log two workouts to see it here")
    assertMissing("the same lift, weight", "Запишите две тренировки, чтобы увидеть его здесь")
  }

  @Test
  fun `a hint without the same lift fails`() {
    assertMissing("the same lift", "Log a lift with weight in two workouts to see it here")
    assertMissing("the same lift", "Запишите упражнение с весом в двух тренировках")
  }

  @Test
  fun `the same workouts are not the same lift`() {
    assertMissing("the same lift", "Log a lift with weight in the same two workouts")
    assertMissing("the same lift", "Запишите упражнение с весом в тех же двух тренировках")
  }

  @Test
  fun `a hint without weight fails`() {
    assertMissing("weight", "Log the same lift in two workouts to see it here")
    assertMissing("weight", "Запишите то же упражнение в двух тренировках")
  }

  @Test
  fun `a hint without the count or without workouts fails`() {
    assertMissing("two", "Log the same lift with weight in more workouts")
    assertMissing("two", "Запишите то же упражнение с весом в разных тренировках")
    assertMissing("workouts", "Log the same lift with weight two times")
    assertMissing("workouts", "Запишите то же упражнение с весом два раза, в две недели")
  }

  @Test
  fun `a word that only contains a required one does not count`() {
    assertMissing("weight", "Log the same weightless lift in two workouts")
    assertMissing("weight", "Log the same bodyweight lift in two workouts")
    assertMissing("weight", "Запишите то же упражнение весной в двух тренировках")
    assertMissing("two", "Log the same lift with weight in 12 workouts")
    assertMissing("workouts", "Запишите то же упражнение с весом в двух тренировочных днях")
  }

  private fun assertMissing(parts: String, hint: String) {
    val failure =
      assertFailsWith<AssertionError>("accepted: '$hint'") {
        assertStrengthHintNamesTwoWorkouts(hint)
      }
    assertContains(failure.message.orEmpty(), "must name $parts: '$hint'")
  }
}
