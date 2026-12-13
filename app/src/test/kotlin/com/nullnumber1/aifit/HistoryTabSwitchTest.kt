package com.nullnumber1.aifit

import androidx.navigation3.runtime.NavKey
import com.nullnumber1.aifit.features.history.HistoryView
import com.nullnumber1.aifit.navigation.Destination
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A tab-bar click must read the stack top before selectTab rewrites it. Otherwise returning to
 * History from another tab looks like reselecting it and resets Progress to Workouts.
 */
class HistoryTabSwitchTest {

  @Test
  fun `returning to History from another tab keeps Progress selected`() {
    listOf(Destination.Home, Destination.Catalog, Destination.Settings).forEach { otherTab ->
      // History tab currently shows Progress; its destination is on top of the stack.
      val backStack = mutableListOf<NavKey>(Destination.Home, Destination.History)
      var historyView = HistoryView.Progress

      historyView = selectTabAndUpdateHistoryView(backStack, otherTab, historyView)
      historyView = selectTabAndUpdateHistoryView(backStack, Destination.History, historyView)

      assertEquals(HistoryView.Progress, historyView, "returned from $otherTab")
      assertEquals(listOf<NavKey>(Destination.Home, Destination.History), backStack)
    }
  }

  @Test
  fun `reselecting the History tab still returns to Workouts`() {
    val backStack = mutableListOf<NavKey>(Destination.Home, Destination.History)
    var historyView = HistoryView.Progress

    historyView = selectTabAndUpdateHistoryView(backStack, Destination.History, historyView)

    assertEquals(HistoryView.Workouts, historyView)
    assertEquals(listOf<NavKey>(Destination.Home, Destination.History), backStack)
  }
}
