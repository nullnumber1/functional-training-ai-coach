package com.nullnumber1.aifit

import androidx.navigation3.runtime.NavKey
import com.nullnumber1.aifit.features.history.HistoryView
import com.nullnumber1.aifit.navigation.Destination

/**
 * Handles a tab-bar click. The current top is captured before [selectTab] rewrites the stack, so
 * [historyViewAfterTabSelect] can tell a History reselection from a return from another tab.
 */
internal fun selectTabAndUpdateHistoryView(
  backStack: MutableList<NavKey>,
  tab: Destination,
  historyView: HistoryView,
): HistoryView {
  val topBeforeSelect = backStack.lastOrNull()
  selectTab(backStack, tab)
  return historyViewAfterTabSelect(tab, topBeforeSelect, historyView)
}
