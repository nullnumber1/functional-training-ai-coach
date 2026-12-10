package com.nullnumber1.aifit.features.workout.edit

import com.nullnumber1.aifit.core.model.MovementPattern

/** Dose fields the item sheet can show. */
internal enum class EditField {
  Sets,
  Reps,
  Time,
  Rest,
  Kg,
  Calories,
  Distance,
}

private val strength =
  setOf(EditField.Sets, EditField.Reps, EditField.Time, EditField.Kg, EditField.Rest)

/** Table of fields that make sense for a catalog pattern; every value in the draft is kept. */
internal val patternFields: Map<MovementPattern, Set<EditField>> = buildMap {
  put(
    MovementPattern.Cardio,
    setOf(EditField.Calories, EditField.Distance, EditField.Time, EditField.Rest),
  )
  put(
    MovementPattern.Carry,
    setOf(EditField.Sets, EditField.Distance, EditField.Time, EditField.Kg, EditField.Rest),
  )
  put(MovementPattern.Locomotion, setOf(EditField.Distance, EditField.Time, EditField.Rest))
  put(
    MovementPattern.Mobility,
    setOf(EditField.Sets, EditField.Reps, EditField.Time, EditField.Rest),
  )
  for (pattern in
    listOf(
      MovementPattern.Squat,
      MovementPattern.Hinge,
      MovementPattern.PushHorizontal,
      MovementPattern.PushVertical,
      MovementPattern.PullHorizontal,
      MovementPattern.PullVertical,
      MovementPattern.Core,
      MovementPattern.Olympic,
    )) {
    put(pattern, strength)
  }
}

/**
 * Fields to show in the sheet: the pattern's table, plus every field that already has a value. An
 * exercise outside the catalog shows all fields, so a plan value is never hidden from the owner.
 */
internal fun editableFields(state: ItemEditState): Set<EditField> = buildSet {
  addAll(state.pattern?.let { patternFields.getValue(it) } ?: EditField.entries.toSet())
  if (state.sets != null) add(EditField.Sets)
  if (state.reps != null) add(EditField.Reps)
  if (state.kg != null) add(EditField.Kg)
  if (state.calories != null) add(EditField.Calories)
  if (state.distanceM != null) add(EditField.Distance)
  if (state.timeSec != null) add(EditField.Time)
  if (state.restSec != null) add(EditField.Rest)
}
