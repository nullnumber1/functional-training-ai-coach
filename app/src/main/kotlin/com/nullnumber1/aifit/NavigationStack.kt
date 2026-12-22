package com.nullnumber1.aifit

import androidx.navigation3.runtime.NavKey
import com.nullnumber1.aifit.navigation.Destination

/**
 * Pops the top screen only when another screen remains underneath it. A double Back tap during an
 * exit animation must never remove the root entry and leave NavDisplay with an empty stack.
 */
internal fun popIfNotRoot(backStack: MutableList<NavKey>) {
  if (backStack.size > 1) {
    backStack.removeLastOrNull()
  }
}

/**
 * Pushes [destination] only when it is not already on top. A double tap on a button that opens a
 * screen, or two identical navigation events from a ViewModel, keep a single entry on the stack. A
 * preview of the same workout is the same screen whatever block it opens at: the first tap wins.
 */
internal fun addIfNotTop(backStack: MutableList<NavKey>, destination: NavKey) {
  if (!destination.isSameScreenAs(backStack.lastOrNull())) {
    backStack.add(destination)
  }
}

private fun NavKey.isSameScreenAs(top: NavKey?): Boolean =
  if (this is Destination.WorkoutPreview && top is Destination.WorkoutPreview) {
    workoutId == top.workoutId
  } else {
    this == top
  }

/** Opens the Today preview; a block row carries the block the preview scrolls to. */
internal fun openTodayPreview(backStack: MutableList<NavKey>, id: String, blockIndex: Int?) {
  addIfNotTop(backStack, Destination.WorkoutPreview(id, blockIndex))
}
