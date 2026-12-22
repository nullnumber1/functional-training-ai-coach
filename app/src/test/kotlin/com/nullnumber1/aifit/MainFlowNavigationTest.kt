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
  fun `quick taps on the hero and block rows open one preview and Back returns to Today`() {
    val taps = listOf(null to 2, 2 to null, 1 to 2)
    taps.forEach { (first, second) ->
      val backStack = mutableListOf<NavKey>(Destination.Home)

      openTodayPreview(backStack, "w1", blockIndex = first)
      openTodayPreview(backStack, "w1", blockIndex = second)

      assertEquals(
        listOf<NavKey>(Destination.Home, Destination.WorkoutPreview("w1", first)),
        backStack,
        "taps on $first and $second",
      )
      popIfNotRoot(backStack)
      assertEquals(listOf<NavKey>(Destination.Home), backStack)
    }
  }

  @Test
  fun `a preview of another workout opens on top`() {
    val backStack = mutableListOf<NavKey>(Destination.Home, Destination.WorkoutPreview("w1", 2))

    openTodayPreview(backStack, "w2", blockIndex = 2)

    assertEquals(Destination.WorkoutPreview("w2", 2), backStack.last())
    assertEquals(3, backStack.size)
  }

  @Test
  fun `exercise rows tapped together open the first card`() =
    assertOneCard(Destination.Catalog) { Destination.ExerciseDetail(it) }

  @Test
  fun `History rows tapped together open the first workout`() =
    assertOneCard(Destination.History) { Destination.HistoryDetail(it) }

  /** Two different rows, one row twice and three rows; after Back another row opens its card. */
  private fun assertOneCard(list: Destination, card: (String) -> Destination) {
    listOf(listOf("a", "b"), listOf("a", "a"), listOf("c", "a", "b")).forEach { rows ->
      val backStack = mutableListOf<NavKey>(Destination.Home, list)

      rows.forEach { addIfNotTop(backStack, card(it)) }

      assertEquals(listOf<NavKey>(Destination.Home, list, card(rows.first())), backStack, "$rows")
      popIfNotRoot(backStack)
      assertEquals(listOf<NavKey>(Destination.Home, list), backStack)
      addIfNotTop(backStack, card("b"))
      assertEquals(card("b"), backStack.last())
    }
  }

  @Test
  fun `cards and screens of another kind follow each other`() {
    val flow =
      listOf<NavKey>(
        Destination.WorkoutPreview("w1"),
        Destination.WorkoutRun("w1"),
        Destination.HistoryDetail("w1"),
        Destination.ExerciseDetail("a"),
      )
    val backStack = mutableListOf<NavKey>(Destination.Home)

    flow.forEach { addIfNotTop(backStack, it) }

    assertEquals(listOf<NavKey>(Destination.Home) + flow, backStack)
  }

  @Test
  fun `repeated opening of the same key keeps one entry`() {
    val backStack = mutableListOf<NavKey>(Destination.Home)

    addIfNotTop(backStack, Destination.Checkin)
    addIfNotTop(backStack, Destination.Checkin)

    assertEquals(listOf<NavKey>(Destination.Home, Destination.Checkin), backStack)
  }
}
