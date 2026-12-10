package com.nullnumber1.aifit.features.workout.log

/**
 * One planned set of a strength block with its logged fact, if any (F8). Indices are zero-based.
 */
data class SetRowUi(
  val itemIndex: Int,
  val setIndex: Int,
  val exerciseName: String,
  val plannedKg: Double?,
  val plannedReps: Int?,
  val loggedKg: Double?,
  val loggedReps: Int?,
  val done: Boolean,
)
