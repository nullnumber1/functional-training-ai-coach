package com.nullnumber1.aifit.core.timer

/** Why a run ended. TimeCap is the for_time limit; Manual is the finish button. */
enum class FinishReason {
  Completed,
  TimeCap,
  Manual,
}

/**
 * An event produced by [TimerEngine.signals] between two instants. Signals come from the schedule,
 * not from ticks, so a service that ticks rarely still observes every phase change.
 */
sealed interface TimerSignal {
  data class PhaseChanged(val phase: TimerPhase, val round: Int) : TimerSignal

  data class ThreeSecondWarning(val phase: TimerPhase, val round: Int) : TimerSignal

  /** A short beep in the last seconds of a phase, growing more frequent towards its end. */
  data class CountdownBeep(val phase: TimerPhase, val round: Int) : TimerSignal

  data class Finished(val reason: FinishReason) : TimerSignal
}
