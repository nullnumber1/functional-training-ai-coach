package com.nullnumber1.aifit.core.timer.runtime

import com.nullnumber1.aifit.core.timer.TimerState
import kotlin.time.Instant

/**
 * Immutable view of the current timer for the screen and the foreground service.
 *
 * [state] comes from the elapsed-time clock rather than a tick counter, so it stays correct after
 * process death. While [paused] is true it describes the frozen position. A finished run keeps its
 * [state] until [WorkoutTimerController.stop] removes the timer.
 *
 * [chronometerBase] is the wall-clock instant a count-up notification counts from: the clock read
 * when this status was published minus [TimerState.totalElapsed]. Pauses are excluded because they
 * are absent from the elapsed time, so a rebuild from the same status keeps the same base without
 * reading the clock again. Null only for statuses built without a wall clock.
 *
 * [startedAtNanos] identifies the run: the elapsed-clock value it started at, restored unchanged
 * from the snapshot after process death. A later run starts at a later value, so two statuses with
 * the same value describe the same run. It is only meaningful within one boot and only for
 * equality. Null only for statuses built without a run identity.
 */
data class TimerStatus(
  val workoutId: String,
  val blockIndex: Int,
  val restOnly: Boolean,
  val state: TimerState,
  val paused: Boolean,
  val chronometerBase: Instant? = null,
  val startedAtNanos: Long? = null,
)
