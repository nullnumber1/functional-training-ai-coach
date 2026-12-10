package com.nullnumber1.aifit.core.model.history.summary

import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import java.time.LocalDate
import java.time.ZoneId

/** Layer-2 context passed to the AI: exact aggregates over the whole workout history (§5.3). */
data class HistorySummary(
  val completedCount: Int,
  val exercises: List<ExerciseStats>,
  val patterns: List<PatternRecency>,
  val attendance: List<WeeklyAttendance>,
  val metcons: List<MetconHistory>,
)

/** Collects every layer-2 aggregate from the same set of completed workouts. */
object HistorySummaryCalculator {
  fun calculate(
    records: List<WorkoutRecord>,
    patternsById: Map<String, MovementPattern>,
    zone: ZoneId,
    today: LocalDate,
  ): HistorySummary =
    HistorySummary(
      completedCount = records.count { it.status == WorkoutStatus.Completed },
      exercises = ExerciseStatsCalculator.exercises(records, zone),
      patterns = ExerciseStatsCalculator.patterns(records, patternsById, zone, today),
      attendance = attendance(records, zone, today),
      metcons = metconHistories(records, zone),
    )
}
