package com.nullnumber1.aifit.core.model.history.summary

import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import java.time.LocalDate
import java.time.ZoneId

/** Layer-2 context passed to the AI: exact aggregates over the whole workout history (§5.3). */
data class HistorySummary(
  val completedCount: Int,
  /** Whole days from the newest completed workout to today; null when none exists. */
  val daysSinceLastWorkout: Int?,
  val exercises: List<ExerciseStats>,
  val patterns: List<PatternRecency>,
  val attendance: List<WeeklyAttendance>,
  val metcons: List<MetconHistory>,
  /** Display names of places by id, so layer 2 reports names instead of opaque ids (F17). */
  val placeNames: Map<String, String> = emptyMap(),
  /** Running distance by week over the same window as [attendance] (F13, §5.3). */
  val running: List<WeeklyRunning> = emptyList(),
  /** Timed run sessions grouped by place and distance rounded to half a kilometer (F13). */
  val repeatedRuns: List<RepeatedRun> = emptyList(),
)

/** Collects every layer-2 aggregate from the same set of completed workouts. */
object HistorySummaryCalculator {
  fun calculate(
    records: List<WorkoutRecord>,
    patternsById: Map<String, MovementPattern>,
    zone: ZoneId,
    today: LocalDate,
    placeNames: Map<String, String> = emptyMap(),
  ): HistorySummary {
    val completed = records.filter { it.status == WorkoutStatus.Completed }
    val attendanceWeeks = attendance(records, zone, today)
    return HistorySummary(
      completedCount = completed.size,
      daysSinceLastWorkout =
        completed
          .map { completedDate(it, zone) }
          .maxOrNull()
          // A completion date after today (clock or zone skew) must not report a negative gap.
          ?.let { (today.toEpochDay() - it.toEpochDay()).toInt().coerceAtLeast(0) },
      exercises = ExerciseStatsCalculator.exercises(records, zone),
      patterns = ExerciseStatsCalculator.patterns(records, patternsById, zone, today),
      attendance = attendanceWeeks,
      metcons = metconHistories(records, zone),
      placeNames = placeNames,
      running = runningByWeek(records, zone, attendanceWeeks.map { it.weekStart }),
      repeatedRuns = repeatedRuns(records, zone),
    )
  }
}
