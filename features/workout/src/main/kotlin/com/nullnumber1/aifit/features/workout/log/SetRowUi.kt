package com.nullnumber1.aifit.features.workout.log

/**
 * One planned set of a strength block, or one round of a run item, with its logged fact if any (F8,
 * F18). Indices are zero-based; [setIndex] is the round number for a run.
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
  val isRun: Boolean = false,
  val blockIndex: Int = 0,
  val plannedDistanceM: Double? = null,
  val plannedTimeSec: Int? = null,
  val loggedDistanceM: Double? = null,
  val loggedTimeSec: Int? = null,
  /** False for a plan-only row in a timed block, where facts are entered by the block result. */
  val interactive: Boolean = true,
) {

  /** Pace of the logged run in seconds per km, or null until distance and time are both entered. */
  val loggedPace: Long?
    get() = loggedDistanceM?.let { distance ->
      loggedTimeSec?.let { RunPace.secondsPerKm(distance, it) }
    }
}
