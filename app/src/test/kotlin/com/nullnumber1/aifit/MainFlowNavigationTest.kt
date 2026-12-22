package com.nullnumber1.aifit

import androidx.navigation3.runtime.NavKey
import com.nullnumber1.aifit.navigation.Destination
import kotlin.test.Test
import kotlin.test.assertEquals

/** Moves of the main workout flow: check-in, preview, run, summary and back to Today. */
class MainFlowNavigationTest {

  @Test
  fun `the first screen is onboarding until it is completed`() {
    assertEquals(Destination.Onboarding, startDestination(onboardingCompleted = false))
    assertEquals(Destination.Home, startDestination(onboardingCompleted = true))
  }

  @Test
  fun `the generated workout replaces the check-in`() {
    val backStack = mutableListOf<NavKey>(Destination.Home, Destination.Checkin)

    replaceTop(backStack, Destination.WorkoutPreview("w1"))

    assertEquals(listOf<NavKey>(Destination.Home, Destination.WorkoutPreview("w1")), backStack)
  }

  @Test
  fun `starting the workout replaces the preview`() {
    val backStack = mutableListOf<NavKey>(Destination.Home, Destination.WorkoutPreview("w1"))

    replaceTop(backStack, Destination.WorkoutRun("w1"))

    assertEquals(listOf<NavKey>(Destination.Home, Destination.WorkoutRun("w1")), backStack)
  }

  @Test
  fun `leaving the summary clears the stack down to Home`() {
    val backStack =
      mutableListOf<NavKey>(
        Destination.Home,
        Destination.WorkoutRun("w1"),
        Destination.Summary("w1"),
      )

    backToHome(backStack)

    assertEquals(listOf<NavKey>(Destination.Home), backStack)
  }

  @Test
  fun `finishing onboarding opens Today with nothing behind it`() {
    val backStack = mutableListOf<NavKey>(Destination.Onboarding)

    backToHome(backStack)

    assertEquals(listOf<NavKey>(Destination.Home), backStack)
  }

  @Test
  fun `two back presses keep the root screen`() {
    val backStack = mutableListOf<NavKey>(Destination.Home, Destination.WorkoutPreview("w1"))

    popIfNotRoot(backStack)
    popIfNotRoot(backStack)

    assertEquals(listOf<NavKey>(Destination.Home), backStack)
  }

  @Test
  fun `replacing the top keeps the root screen underneath`() {
    val backStack = mutableListOf<NavKey>(Destination.Home)

    replaceTop(backStack, Destination.WorkoutPreview("w1"))

    assertEquals(listOf<NavKey>(Destination.Home, Destination.WorkoutPreview("w1")), backStack)
  }

  @Test
  fun `today preview callbacks push the workout and the block`() {
    val hero = mutableListOf<NavKey>(Destination.Home)
    openTodayPreview(hero, "w1", blockIndex = null)
    assertEquals(listOf<NavKey>(Destination.Home, Destination.WorkoutPreview("w1", null)), hero)

    val block = mutableListOf<NavKey>(Destination.Home)
    openTodayPreview(block, "w1", blockIndex = 2)
    assertEquals(listOf<NavKey>(Destination.Home, Destination.WorkoutPreview("w1", 2)), block)
  }

  @Test
  fun `repeated opening of the same key keeps one entry`() {
    val backStack = mutableListOf<NavKey>(Destination.Home)

    addIfNotTop(backStack, Destination.Checkin)
    addIfNotTop(backStack, Destination.Checkin)

    assertEquals(listOf<NavKey>(Destination.Home, Destination.Checkin), backStack)
  }
}
