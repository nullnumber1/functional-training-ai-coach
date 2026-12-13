package com.nullnumber1.aifit.core.model.history.summary

import com.nullnumber1.aifit.core.model.MovementPattern
import java.time.LocalDate

/**
 * One exercise in one completed workout. Aggregated when the exercise appears in several positions.
 */
data class ExerciseSession(
  val date: LocalDate,
  val workoutId: String,
  val topKg: Double?,
  val volumeKg: Double,
  val totalReps: Int,
  /** Best bodyweight rep count in one done set; null when no such set was logged. */
  val maxBodyweightReps: Int? = null,
  /** Longest timed hold in one done set; null when no such set was logged. */
  val maxHoldSec: Int? = null,
  /** Total distance logged for the exercise; null when no distance was logged. */
  val distanceM: Double? = null,
  /** Total time spent on logged distance; null when no such time was logged. */
  val runTimeSec: Int? = null,
)

/** Direction of the change in top weight relative to the recent baseline. */
enum class Trend {
  Up,
  Flat,
  Down,
}

/** Per-exercise summary for AI context layer 2 (requirements §5.3). */
data class ExerciseStats(
  val exerciseId: String,
  /** Ascending by date; [last] is the most recent session. */
  val sessions: List<ExerciseSession>,
  val bestTopKg: Double?,
  val bestTopKgDate: LocalDate?,
  val trend: Trend?,
  /** Best bodyweight rep count across sessions; null when no such set was logged. */
  val bestBodyweightReps: Int? = null,
  /** Date of [bestBodyweightReps], the earliest session on a tie; null with no such set. */
  val bestBodyweightRepsDate: LocalDate? = null,
) {
  val last: ExerciseSession
    get() = sessions.last()
}

/** When a movement pattern was last trained; [daysSince] is null when it never was. */
data class PatternRecency(
  val pattern: MovementPattern,
  val lastDate: LocalDate?,
  val daysSince: Int?,
)
