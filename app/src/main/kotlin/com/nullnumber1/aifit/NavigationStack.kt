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
 * screen, or two identical navigation events from a ViewModel, keep a single entry on the stack.
 */
internal fun addIfNotTop(backStack: MutableList<NavKey>, destination: NavKey) {
  if (backStack.lastOrNull() != destination) {
    backStack.add(destination)
  }
}

/** Opens the Today preview; a block row carries the block the preview scrolls to. */
internal fun openTodayPreview(backStack: MutableList<NavKey>, id: String, blockIndex: Int?) {
  addIfNotTop(backStack, Destination.WorkoutPreview(id, blockIndex))
}
