package com.nullnumber1.aifit.core.timer.runtime

import com.nullnumber1.aifit.core.timer.TimerState

/**
 * Immutable view of the current timer for the screen and the foreground service.
 *
 * [state] comes from the elapsed-time clock rather than a tick counter, so it stays correct after
 * process death. While [paused] is true it describes the frozen position. A finished run keeps its
 * [state] until [WorkoutTimerController.stop] removes the timer.
 */
data class TimerStatus(
  val workoutId: String,
  val blockIndex: Int,
  val restOnly: Boolean,
  val state: TimerState,
  val paused: Boolean,
)
