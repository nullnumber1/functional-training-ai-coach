package com.nullnumber1.aifit.features.workout.log

import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.history.MetconResult

/** Which inputs a metcon result asks for: amrap, for_time or fixed-round formats. */
enum class MetconInputMode {
  RoundsAndReps,
  Time,
  Rounds,
}

/**
 * Result being entered after a metcon timer ends. Unused fields stay at their defaults so the saved
 * fact never contains stale input from another mode.
 */
data class MetconResultState(
  val blockIndex: Int,
  val mode: MetconInputMode,
  val timeCapSec: Int?,
  val rounds: Int,
  val extraReps: Int,
  val timeSec: Int,
  val cappedOut: Boolean,
) {
  fun toResult(): MetconResult =
    when (mode) {
      MetconInputMode.RoundsAndReps ->
        MetconResult(blockIndex, rounds, extraReps, null, cappedOut = false)
      MetconInputMode.Time ->
        if (cappedOut) {
          MetconResult(blockIndex, rounds, extraReps, null, cappedOut = true)
        } else {
          MetconResult(blockIndex, null, null, timeSec, cappedOut = false)
        }
      MetconInputMode.Rounds -> MetconResult(blockIndex, rounds, null, null, cappedOut = false)
    }

  companion object {
    const val MAX_ROUNDS = 100
    const val MAX_EXTRA_REPS = 100
    /** formatClock caps displayed durations at 59:59. */
    const val MAX_TIME_SEC = 59 * 60 + 59
  }
}

/** Formats without their own result input (plain sets and flows) have no metcon mode. */
fun metconModeOf(format: BlockFormat): MetconInputMode? =
  when (format) {
    BlockFormat.Amrap -> MetconInputMode.RoundsAndReps
    BlockFormat.ForTime -> MetconInputMode.Time
    BlockFormat.Emom,
    BlockFormat.Intervals,
    BlockFormat.Tabata -> MetconInputMode.Rounds
    BlockFormat.Sets,
    BlockFormat.Flow -> null
  }
