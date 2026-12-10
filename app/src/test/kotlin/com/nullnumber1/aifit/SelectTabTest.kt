package com.nullnumber1.aifit

import androidx.navigation3.runtime.NavKey
import com.nullnumber1.aifit.navigation.Destination
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

/** Switching tabs must keep the original Home entry, so its saved state and ViewModel survive. */
class SelectTabTest {

  @Test
  fun `switching tabs keeps the original Home entry`() {
    val home = Destination.Home
    val backStack = mutableListOf<NavKey>(home, Destination.History)

    selectTab(backStack, Destination.Catalog)

    assertEquals(listOf<NavKey>(Destination.Home, Destination.Catalog), backStack)
    assertSame(home, backStack[0])
  }

  @Test
  fun `selecting Home removes the screens above it`() {
    val home = Destination.Home
    val backStack =
      mutableListOf<NavKey>(
        home,
        Destination.Catalog,
        Destination.ExerciseDetail("synthetic-exercise"),
      )

    selectTab(backStack, Destination.Home)

    assertEquals(listOf<NavKey>(home), backStack)
    assertSame(home, backStack[0])
  }

  @Test
  fun `switching tabs neither clears the stack nor removes its first entry`() {
    val backStack = CountingBackStack(mutableListOf<NavKey>(Destination.Home, Destination.History))

    selectTab(backStack, Destination.Settings)

    assertEquals(listOf<NavKey>(Destination.Home, Destination.Settings), backStack)
    assertEquals(0, backStack.clearCalls)
    assertEquals(0, backStack.removeAtZeroCalls)
  }

  @Test
  fun `a stack without Home is rebuilt around the selected tab`() {
    val backStack = mutableListOf<NavKey>(Destination.Onboarding)

    selectTab(backStack, Destination.History)

    assertEquals(listOf<NavKey>(Destination.Home, Destination.History), backStack)
  }

  @Test
  fun `Back from a tab child returns to the surviving Home`() {
    val home = Destination.Home
    val backStack = mutableListOf<NavKey>(home, Destination.History)

    selectTab(backStack, Destination.Catalog)
    backStack.add(Destination.ExerciseDetail("synthetic-exercise"))
    backStack.removeLastOrNull()
    assertEquals(listOf<NavKey>(home, Destination.Catalog), backStack)
    backStack.removeLastOrNull()

    assertEquals(listOf<NavKey>(home), backStack)
    assertSame(home, backStack.single())
  }
}

/** Counts the operations that would destroy Home's saved state and ViewModel. */
private class CountingBackStack(
  private val delegate: MutableList<NavKey>,
) : MutableList<NavKey> by delegate {
  var clearCalls = 0
    private set

  var removeAtZeroCalls = 0
    private set

  override fun clear() {
    clearCalls++
    delegate.clear()
  }

  override fun removeAt(index: Int): NavKey {
    if (index == 0) removeAtZeroCalls++
    return delegate.removeAt(index)
  }
}
