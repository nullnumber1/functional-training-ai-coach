package com.nullnumber1.aifit.features.workout.log

/**
 * One planned set of a strength block, or one round of a run item, with its logged fact if any (F8,
 * F18). Indices are zero-based; [setIndex] is the round number for a run. An item dosed only in
 * calories carries [plannedCalories] so the plan column can show it instead of "No data"; the log
 * has no calories field, so a fact is entered by marking the row done like any other set.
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
  /** Prescribed calories of a cardio item such as Air Bike, Row or Ski (kcal). */
  val plannedCalories: Int? = null,
) {

  /** Pace of the logged run in seconds per km, or null until distance and time are both entered. */
  val loggedPace: Long?
    get() = loggedDistanceM?.let { distance ->
      loggedTimeSec?.let { RunPace.secondsPerKm(distance, it) }
    }
}
