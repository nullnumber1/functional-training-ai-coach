package com.nullnumber1.aifit.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * Every screen of the app. Features render destinations; only `:app` assembles the graph. Adding a
 * destination also changes the navigation host in `:app`.
 */
@Serializable
sealed interface Destination : NavKey {
  @Serializable data object Onboarding : Destination

  @Serializable data object Home : Destination

  @Serializable data object Checkin : Destination

  /**
   * [blockIndex] scrolls the preview to that block once it opens; null keeps the top of the plan.
   * The default keeps back stacks saved by older builds readable.
   */
  @Serializable
  data class WorkoutPreview(val workoutId: String, val blockIndex: Int? = null) : Destination

  @Serializable data class WorkoutRun(val workoutId: String) : Destination

  @Serializable data class Summary(val workoutId: String) : Destination

  @Serializable data object History : Destination

  @Serializable data class HistoryDetail(val workoutId: String) : Destination

  /**
   * Not a screen any more: never open it. A saved back stack names its keys by class, so without
   * this one a stack saved by an older version cannot be read. The host replaces it by [History].
   */
  @Serializable data object Progress : Destination

  @Serializable data object Catalog : Destination

  @Serializable data class ExerciseDetail(val exerciseId: String) : Destination

  @Serializable data object Settings : Destination
}
