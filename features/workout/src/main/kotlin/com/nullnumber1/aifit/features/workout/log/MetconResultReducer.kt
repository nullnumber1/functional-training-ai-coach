package com.nullnumber1.aifit.features.workout.log

private const val SECONDS_PER_MINUTE = 60

/** Actions of the metcon result sheet. Time events take a signed number of minutes/seconds. */
sealed interface MetconResultEvent {
  data class RoundsChanged(val rounds: Int) : MetconResultEvent

  data class ExtraRepsChanged(val extraReps: Int) : MetconResultEvent

  data class TimeChanged(val timeSec: Int) : MetconResultEvent

  data class MinutesAdjusted(val minutes: Int) : MetconResultEvent

  data class SecondsAdjusted(val seconds: Int) : MetconResultEvent

  data class CappedOutChanged(val cappedOut: Boolean) : MetconResultEvent
}

/** Pure reducer: all counters are clamped, the clock never exceeds 59:59. */
object MetconResultReducer {
  fun reduce(state: MetconResultState, event: MetconResultEvent): MetconResultState =
    when (event) {
      is MetconResultEvent.RoundsChanged ->
        state.copy(rounds = event.rounds.coerceIn(0, MetconResultState.MAX_ROUNDS))
      is MetconResultEvent.ExtraRepsChanged ->
        state.copy(extraReps = event.extraReps.coerceIn(0, MetconResultState.MAX_EXTRA_REPS))
      is MetconResultEvent.TimeChanged -> state.copy(timeSec = clampTime(event.timeSec))
      is MetconResultEvent.MinutesAdjusted ->
        state.copy(timeSec = clampTime(state.timeSec + event.minutes * SECONDS_PER_MINUTE))
      is MetconResultEvent.SecondsAdjusted ->
        state.copy(timeSec = clampTime(state.timeSec + event.seconds))
      is MetconResultEvent.CappedOutChanged -> state.copy(cappedOut = event.cappedOut)
    }

  private fun clampTime(timeSec: Int): Int = timeSec.coerceIn(0, MetconResultState.MAX_TIME_SEC)
}
