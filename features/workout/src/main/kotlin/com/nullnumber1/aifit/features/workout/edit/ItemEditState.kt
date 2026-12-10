package com.nullnumber1.aifit.features.workout.edit

import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.MovementPattern

/** A catalog exercise offered by the manual-edit exercise picker. */
data class ExerciseOption(val id: String, val name: String, val pattern: MovementPattern)

/**
 * Draft of one [Item]. The catalog pattern chooses which dose fields the sheet edits; a value the
 * sheet does not expose is carried over unchanged. A load without kilograms keeps its RPE or
 * percent1rm.
 */
data class ItemEditState(
  val exerciseId: String?,
  val exerciseName: String,
  /** Null when the exercise is not in the catalog (a proposed new exercise). */
  val pattern: MovementPattern?,
  val sets: Int?,
  val reps: Int?,
  val kg: Double?,
  val calories: Int?,
  val distanceM: Int?,
  val timeSec: Int?,
  val restSec: Int?,
  val original: Item,
) {
  /** Applies the draft to the original item without touching fields outside this sheet. */
  fun toItem(): Item =
    original.copy(
      exerciseId = exerciseId,
      newExercise = if (exerciseId == null) original.newExercise else null,
      sets = sets,
      reps = reps,
      calories = calories,
      distanceM = distanceM,
      timeSec = timeSec,
      restSec = restSec,
      // An explicit kilogram value replaces every other load representation; with no kilograms the
      // original RPE/percent1rm load stays untouched.
      load = if (kg == null) original.load else Load(kg = kg, rpe = null, percent1rm = null),
    )
}
