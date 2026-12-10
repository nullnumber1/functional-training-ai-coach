package com.nullnumber1.aifit.core.timer.active

import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.TimerSpec
import kotlinx.serialization.Serializable

/**
 * Everything [ActiveTimer.restore] needs after process death. All `nanos` fields except
 * [signalledUntilNanos] are clock values from [ElapsedTimeSource.nanosOf]; [signalledUntilNanos] is
 * a timeline position in nanoseconds, restored into `TimerProgress.signalledUntil` so events are
 * not repeated. [pausedTotalNanos] and [skippedNanos] are non-negative; an open pause is
 * [pausedAtNanos] and [finishedAtNanos] is a manual finish (both set and equal when finished while
 * paused). A rest timer uses [BlockFormat.Sets] and keeps its duration in [TimerSpec.durationSec].
 * Clock values are only meaningful within one boot; [ActiveTimer.restore] rejects a snapshot that
 * contradicts itself or the current clock.
 */
@Serializable
data class TimerSnapshot(
  val workoutId: String,
  val blockIndex: Int,
  val format: BlockFormat,
  val spec: TimerSpec,
  val restOnly: Boolean,
  val startedAtNanos: Long,
  val pausedTotalNanos: Long,
  val pausedAtNanos: Long?,
  val skippedNanos: Long,
  val finishedAtNanos: Long?,
  val signalledUntilNanos: Long,
)
