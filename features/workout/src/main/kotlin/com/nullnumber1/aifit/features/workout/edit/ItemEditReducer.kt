package com.nullnumber1.aifit.features.workout.edit

import com.nullnumber1.aifit.core.model.WorkoutValidator

/** Bounds shared with the validator that gates plans before they are shown to the owner. */
internal val editLimits: WorkoutValidator.Limits = WorkoutValidator.Limits()

/** User actions on the item edit sheet. Deltas carry the UI step; the reducer owns the limits. */
sealed interface ItemEditEvent {
  data class SetsDelta(val delta: Int) : ItemEditEvent

  data class RepsDelta(val delta: Int) : ItemEditEvent

  data class KgDelta(val delta: Double) : ItemEditEvent

  data class KgText(val text: String) : ItemEditEvent

  /** One calorie at a time; the UI sends a unit delta. */
  data class CaloriesDelta(val delta: Int) : ItemEditEvent

  /** Meters, in steps of ten; the UI sends the meter delta. */
  data class DistanceDelta(val delta: Int) : ItemEditEvent

  data class TimeDelta(val delta: Int) : ItemEditEvent

  data class RestDelta(val delta: Int) : ItemEditEvent

  data class Exercise(val option: ExerciseOption) : ItemEditEvent
}

/** Pure reducer for [ItemEditState]; a rejected edit returns the very same state. */
object ItemEditReducer {
  fun reduce(state: ItemEditState, event: ItemEditEvent): ItemEditState {
    val result =
      when (event) {
        is ItemEditEvent.SetsDelta ->
          state.copy(sets = stepped(state.sets, event.delta, MIN_SETS, editLimits.maxSets))
        is ItemEditEvent.RepsDelta ->
          state.copy(
            reps =
              stepped(state.reps, event.delta, MIN_REPS, uncapped(editLimits.maxReps, state.reps)),
          )
        is ItemEditEvent.KgDelta -> state.copy(kg = steppedKg(state.kg, event.delta))
        is ItemEditEvent.KgText -> state.copy(kg = parsedKg(event.text, state.kg))
        is ItemEditEvent.CaloriesDelta ->
          state.copy(
            calories = stepped(state.calories, event.delta, MIN_CALORIES, editLimits.maxCalories),
          )
        is ItemEditEvent.DistanceDelta ->
          state.copy(
            distanceM =
              stepped(
                state.distanceM,
                event.delta,
                MIN_DISTANCE_M,
                uncapped(MAX_EDIT_DISTANCE_M, state.distanceM),
              ),
          )
        is ItemEditEvent.TimeDelta ->
          state.copy(
            timeSec =
              stepped(
                state.timeSec,
                event.delta,
                SECOND_STEP,
                uncapped(editLimits.maxBlockSeconds, state.timeSec),
              ),
          )
        is ItemEditEvent.RestDelta ->
          state.copy(
            restSec = stepped(state.restSec, event.delta, NO_SECONDS, editLimits.maxRestSeconds),
          )
        is ItemEditEvent.Exercise ->
          state.copy(
            exerciseId = event.option.id,
            exerciseName = event.option.name,
            pattern = event.option.pattern,
          )
      }
    return if (result == state) state else result
  }

  /**
   * An unset value starts at the minimum on the first press, in either direction; otherwise see
   * [stepWithin]. A step at a boundary is a no-op.
   */
  private fun stepped(current: Int?, delta: Int, min: Int, max: Int): Int? =
    if (current == null) min else stepWithin(current, delta, min, max)

  /** A stepper cap that does not clamp a larger planned value: that value stays and steps down. */
  private fun uncapped(cap: Int, current: Int?): Int = maxOf(cap, current ?: cap)

  /** The validator accepts (0, maxKg]; the stepper reaches it from the first step up. */
  private fun steppedKg(current: Double?, delta: Double): Double? =
    if (current == null) KG_STEP else stepWithin(current, delta, KG_STEP, editLimits.maxKg)

  /** Manual entry accepts a comma or a dot; a value of zero kilograms is not a valid load. */
  internal fun isKgTextInvalid(text: String): Boolean {
    val normalized = normalizeKg(text)
    if (normalized.isEmpty()) return false
    val value = normalized.toDoubleOrNull()
    return value == null || !value.isFinite() || value <= 0.0 || value > editLimits.maxKg
  }

  /**
   * Manual entry accepts a comma or a dot; invalid or out-of-range text leaves the value alone.
   * Empty text means "no kilograms edited", so [ItemEditState.toItem] keeps the original load.
   */
  private fun parsedKg(text: String, current: Double?): Double? {
    val normalized = normalizeKg(text)
    return when {
      normalized.isEmpty() -> null
      isKgTextInvalid(text) -> current
      else -> normalized.toDoubleOrNull() ?: current
    }
  }

  private fun normalizeKg(text: String): String = text.trim().replace(',', '.').removeSuffix(".")
}

private const val MIN_SETS = 1
private const val MIN_REPS = 1
/** The first calorie press starts at one; the ceiling is the validator's. */
internal const val MIN_CALORIES = 1
/** Distance uses a narrower editor cap than the validator's ten kilometers. */
internal const val MIN_DISTANCE_M = 10
internal const val DISTANCE_STEP_M = 10
internal const val MAX_EDIT_DISTANCE_M = 5_000
private const val NO_SECONDS = 0
/** A timed dose must stay positive; the step also defines the first reachable value. */
internal const val SECOND_STEP = 15
private const val KG_STEP = 2.5
