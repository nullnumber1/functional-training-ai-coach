package com.nullnumber1.aifit.core.timer.runtime

import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.TimerSpec
import kotlinx.coroutines.flow.StateFlow

/**
 * Commands and the single observable status of the timer runtime.
 *
 * [status] is `null` when no timer is loaded; [TimerRuntime.restore] can load one from a snapshot.
 * Every command writes a snapshot. A new [startBlock] or [startRest] replaces the current run, and
 * no signal of the replaced run is delivered afterwards.
 */
interface WorkoutTimerController {
  /** `null` means there is no timer; a finished timer stays visible until [stop]. */
  val status: StateFlow<TimerStatus?>

  /** Starts a timed block; untimed formats are rejected by the timer engine. */
  fun startBlock(workoutId: String, blockIndex: Int, format: BlockFormat, spec: TimerSpec)

  /** Starts the countdown between sets with a duration in seconds. */
  fun startRest(workoutId: String, blockIndex: Int, seconds: Int)

  /** Freezes the run and flushes the signals pending at this instant. */
  fun pause()

  /** Continues from the frozen position, discounting the whole pause. */
  fun resume()

  /** Jumps to the next phase, delivering the events the engine reports for the jump. */
  fun skipPhase()

  /** Ends the run, delivering `Finished(Manual)` through the signal sink. */
  fun finish()

  /** Removes the timer and its snapshot; [status] becomes `null`. */
  fun stop()

  /**
   * Clears only the persisted snapshot, without changing [status]. Restart and cancel call this
   * after [stop] so a run cannot be restored into the workout they just reset (#372).
   */
  fun clearSnapshot()
}
