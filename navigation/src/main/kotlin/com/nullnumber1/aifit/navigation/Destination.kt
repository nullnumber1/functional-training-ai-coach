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

  @Serializable data class WorkoutPreview(val workoutId: String) : Destination

  @Serializable data class WorkoutRun(val workoutId: String) : Destination

  @Serializable data class Summary(val workoutId: String) : Destination

  @Serializable data object History : Destination

  @Serializable data class HistoryDetail(val workoutId: String) : Destination

  @Serializable data object Progress : Destination

  @Serializable data object Catalog : Destination

  @Serializable data class ExerciseDetail(val exerciseId: String) : Destination

  @Serializable data object Settings : Destination
}
