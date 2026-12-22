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

/** Reselecting the History tab returns its shared view to Workouts; any other tab keeps it. */
internal fun historyViewAfterTabSelect(
  tab: Destination,
  top: NavKey?,
  current: HistoryView,
): HistoryView =
  if (tab == Destination.History && top == Destination.History) {
    HistoryView.Workouts
  } else {
    current
  }

/**
 * Turns every [Destination.Progress] of a back stack saved by an older version into
 * [Destination.History]. Returns true when there was one, so the host opens the Progress view.
 */
internal fun replaceSavedProgress(backStack: MutableList<NavKey>): Boolean {
  if (Destination.Progress !in backStack) return false
  val replaced = backStack.map { if (it == Destination.Progress) Destination.History else it }
  backStack.clear()
  // Progress was opened from History: the two must not become the same screen twice in a row.
  replaced.forEach { if (backStack.lastOrNull() != it) backStack.add(it) }
  return true
}
