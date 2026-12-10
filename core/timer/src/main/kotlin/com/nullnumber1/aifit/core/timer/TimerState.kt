package com.nullnumber1.aifit.core.timer

import kotlin.time.Duration

/** The stage of a timer run. Countdown precedes every format; Finished is terminal. */
enum class TimerPhase {
  Countdown,
  Work,
  Rest,
  Finished,
}

/**
 * Immutable view of a timer at one instant.
 *
 * All durations are non-negative. [phaseElapsed] and [phaseRemaining] describe the current phase;
 * [totalElapsed] is measured from the start of the run, including the initial countdown. In
 * [TimerPhase.Finished] both phase durations are zero and [totalElapsed] is clamped to the end of
 * the run.
 *
 * [round] is 1-based within [totalRounds], and 0 during Countdown. A Rest belongs to the round that
 * just ended. Formats without rounds report 1 of 1.
 *
 * [finishReason] is `null` unless [phase] is [TimerPhase.Finished]: `Manual` when the finish button
 * ended the run, otherwise the reason the schedule reached its end (for_time reports `TimeCap`). It
 * is part of the state so a restored run can be explained from a single [TimerEngine.state] call.
 *
 * [threeSecondWarning] is true only while a warning is scheduled for the current phase, that is in
 * its last three seconds and only if the phase lasts longer than three seconds. Phases of three
 * seconds or less have no warning signal, so this stays false for the whole phase.
 */
data class TimerState(
  val phase: TimerPhase,
  val phaseElapsed: Duration,
  val phaseRemaining: Duration,
  val totalElapsed: Duration,
  val round: Int,
  val totalRounds: Int,
  val threeSecondWarning: Boolean,
  val finishReason: FinishReason?,
)
