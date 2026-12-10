package com.nullnumber1.aifit.features.workout.edit

import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutValidator
import com.nullnumber1.aifit.core.model.timedBlockSeconds

/** Fields of [TimerSpec] the timer sheet can change. */
enum class TimerField {
  DurationSec,
  TimeCapSec,
  IntervalSec,
  WorkSec,
  RestSec,
  Rounds,
}

/** A single increment of a timer field; [delta] must be a whole number of field steps. */
sealed interface TimerEditEvent {
  data class Field(val name: TimerField, val delta: Int) : TimerEditEvent
}

/** Draft of a timer: the block format decides which fields the sheet may edit. */
data class TimerEditState(val format: BlockFormat, val timer: TimerSpec)

/** Pure reducer for [TimerEditState]; fields irrelevant to the format are ignored. */
object TimerEditReducer {
  fun reduce(state: TimerEditState, event: TimerEditEvent): TimerEditState =
    when (event) {
      is TimerEditEvent.Field -> {
        val isRounds = event.name == TimerField.Rounds
        val step = if (isRounds) ROUND_STEP else SECOND_STEP
        val current = state.timer.value(event.name)
        val next = stepped(current, event.delta, step, event.name, state.format)
        val timer = state.timer.with(event.name, next)
        if (
          event.name in editableFields(state.format) && next != current && fitsBlock(state, timer)
        ) {
          state.copy(timer = timer)
        } else {
          state
        }
      }
    }

  /** [BlockFormat.Sets] and [BlockFormat.Flow] have no timer sheet. */
  internal fun editableFields(format: BlockFormat): Set<TimerField> =
    when (format) {
      BlockFormat.Sets,
      BlockFormat.Flow -> emptySet()
      BlockFormat.Amrap -> setOf(TimerField.DurationSec)
      BlockFormat.Emom -> setOf(TimerField.IntervalSec, TimerField.Rounds)
      BlockFormat.ForTime -> setOf(TimerField.TimeCapSec)
      BlockFormat.Intervals,
      BlockFormat.Tabata -> setOf(TimerField.WorkSec, TimerField.RestSec, TimerField.Rounds)
    }

  /** Validator maxima: block-length fields, interval fields, rest and rounds are separate. */
  private fun maxFor(field: TimerField): Int =
    when (field) {
      TimerField.DurationSec,
      TimerField.TimeCapSec -> editLimits.maxBlockSeconds
      TimerField.IntervalSec,
      TimerField.WorkSec -> editLimits.maxIntervalSeconds
      TimerField.RestSec -> editLimits.maxRestSeconds
      TimerField.Rounds -> editLimits.maxRounds
    }

  /**
   * Smallest value the stepper reaches: the validator accepts a rest of zero, every other field
   * must be positive, and seconds move on the [SECOND_STEP] grid.
   */
  private fun minFor(field: TimerField): Int =
    when (field) {
      TimerField.RestSec -> 0
      TimerField.Rounds -> MIN_ROUNDS
      else -> SECOND_STEP
    }

  /**
   * An unset field starts at its format default on the first press, or at its minimum when the
   * format has no default for it; otherwise see [stepWithin]. The first press sets the default in
   * both directions and does not add a step to it. The default obeys the same validator bounds.
   */
  private fun stepped(
    current: Int?,
    delta: Int,
    step: Int,
    field: TimerField,
    format: BlockFormat,
  ): Int? =
    when {
      delta == 0 || delta % step != 0 -> current
      current != null -> stepWithin(current, delta, minFor(field), maxFor(field))
      else -> formatDefault(format, field)?.coerceIn(minFor(field), maxFor(field)) ?: minFor(field)
    }

  /**
   * Length comes from [timedBlockSeconds], the same function the validator uses. It also caps the
   * whole block at [WorkoutValidator.Limits.maxBlockSeconds]: a step that lengthens a block past it
   * is rejected, a step that shortens it is always allowed.
   */
  private fun fitsBlock(state: TimerEditState, next: TimerSpec): Boolean {
    val after = timedBlockSeconds(state.format, next) ?: return true
    val before = timedBlockSeconds(state.format, state.timer) ?: 0
    return after <= editLimits.maxBlockSeconds || after <= before
  }

  private fun TimerSpec.value(field: TimerField): Int? =
    when (field) {
      TimerField.DurationSec -> durationSec
      TimerField.TimeCapSec -> timeCapSec
      TimerField.IntervalSec -> intervalSec
      TimerField.WorkSec -> workSec
      TimerField.RestSec -> restSec
      TimerField.Rounds -> rounds
    }

  private fun TimerSpec.with(field: TimerField, value: Int?): TimerSpec =
    when (field) {
      TimerField.DurationSec -> copy(durationSec = value)
      TimerField.TimeCapSec -> copy(timeCapSec = value)
      TimerField.IntervalSec -> copy(intervalSec = value)
      TimerField.WorkSec -> copy(workSec = value)
      TimerField.RestSec -> copy(restSec = value)
      TimerField.Rounds -> copy(rounds = value)
    }
}

/**
 * Defaults from the timer requirements, used only by the first press on an unset field. Other
 * format and field pairs have no default, so the stepper falls back to the field minimum.
 */
internal fun formatDefault(format: BlockFormat, field: TimerField): Int? =
  when (format) {
    BlockFormat.Emom -> if (field == TimerField.IntervalSec) EMOM_INTERVAL_DEFAULT_SEC else null
    BlockFormat.Tabata ->
      when (field) {
        TimerField.WorkSec -> TABATA_WORK_DEFAULT_SEC
        TimerField.RestSec -> TABATA_REST_DEFAULT_SEC
        TimerField.Rounds -> TABATA_ROUNDS_DEFAULT
        else -> null
      }
    else -> null
  }

internal const val ROUND_STEP = 1
private const val MIN_ROUNDS = 1
private const val EMOM_INTERVAL_DEFAULT_SEC = 60
private const val TABATA_WORK_DEFAULT_SEC = 20
private const val TABATA_REST_DEFAULT_SEC = 10
private const val TABATA_ROUNDS_DEFAULT = 8
