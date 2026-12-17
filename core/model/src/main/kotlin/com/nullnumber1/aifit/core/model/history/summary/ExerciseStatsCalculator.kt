package com.nullnumber1.aifit.core.model.history.summary

import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.model.resolveExerciseId
import java.time.LocalDate
import java.time.ZoneId
import kotlin.time.Instant

/** Layer-2 context: free, exact aggregates over completed workouts (requirements §5.3). */
object ExerciseStatsCalculator {
  private const val TREND_BASELINE_SESSIONS = 3
  private const val UP_RATIO = 1.025
  private const val DOWN_RATIO = 0.975

  /** Sorted by the date of the last session descending, then by exercise id. */
  fun exercises(records: List<WorkoutRecord>, zone: ZoneId): List<ExerciseStats> {
    val sessionsByExercise = mutableMapOf<String, MutableList<TimedSession>>()
    records
      .filter { it.status == WorkoutStatus.Completed }
      .forEach { record ->
        val completedAt = completedInstant(record)
        val date = completedDate(record, zone)
        val positionsByExercise = mutableMapOf<String, MutableList<Position>>()
        record.plan.blocks.forEachIndexed { blockIndex, block ->
          block.items.forEachIndexed { itemIndex, item ->
            val exerciseId = item.exerciseId?.let(::resolveExerciseId)
            if (exerciseId != null) {
              positionsByExercise
                .getOrPut(exerciseId) { mutableListOf() }
                .add(Position(blockIndex, itemIndex))
            }
          }
        }
        positionsByExercise.forEach { (exerciseId, positions) ->
          sessionsByExercise
            .getOrPut(exerciseId) { mutableListOf() }
            .add(TimedSession(completedAt, session(record, date, positions)))
        }
      }
    return sessionsByExercise
      .map { (exerciseId, sessions) -> stats(exerciseId, sessions) }
      .sortedWith(compareByDescending<ExerciseStats> { it.last.date }.thenBy { it.exerciseId })
  }

  /** One entry per movement pattern in enum order, including patterns never trained. */
  fun patterns(
    records: List<WorkoutRecord>,
    patternsById: Map<String, MovementPattern>,
    zone: ZoneId,
    today: LocalDate,
  ): List<PatternRecency> {
    val lastDates = mutableMapOf<MovementPattern, LocalDate>()
    records
      .filter { it.status == WorkoutStatus.Completed }
      .forEach { record ->
        val date = completedDate(record, zone)
        record.plan.blocks
          .asSequence()
          .flatMap { it.items.asSequence() }
          .forEach { item ->
            val pattern =
              item.newExercise?.pattern
                ?: item.exerciseId?.let { patternsById[resolveExerciseId(it)] }
            if (pattern != null) {
              val previous = lastDates[pattern]
              if (previous == null || date > previous) {
                lastDates[pattern] = date
              }
            }
          }
      }
    return MovementPattern.entries.map { pattern ->
      val lastDate = lastDates[pattern]
      PatternRecency(
        pattern = pattern,
        lastDate = lastDate,
        // A last date after today (clock or zone skew) must not report a negative recency.
        daysSince =
          lastDate?.let { (today.toEpochDay() - it.toEpochDay()).toInt().coerceAtLeast(0) },
      )
    }
  }

  private data class Position(val blockIndex: Int, val itemIndex: Int)

  private data class TimedSession(val completedAt: Instant, val session: ExerciseSession)

  // WorkoutRecord.init already guarantees this for completed records; repeated for a non-null
  // value at this call site.
  private fun completedInstant(record: WorkoutRecord): Instant =
    checkNotNull(record.completedAt) { "Completed WorkoutRecord requires completedAt" }

  private fun session(
    record: WorkoutRecord,
    date: LocalDate,
    positions: List<Position>,
  ): ExerciseSession {
    val logs = positions.flatMap { position ->
      record.setLogs.filter { log ->
        log.blockIndex == position.blockIndex && log.itemIndex == position.itemIndex && log.done
      }
    }
    val weighed = logs.mapNotNull { log ->
      val kg = log.kg
      val reps = log.reps
      if (kg != null && reps != null && reps > 0) kg to reps else null
    }
    val maxBodyweightReps =
      logs
        .filter { it.kg == null && it.distanceM == null }
        .mapNotNull { it.reps }
        .filter { it > 0 }
        .maxOrNull()
    val maxHoldSec =
      logs.filter { it.distanceM == null }.mapNotNull { it.timeSec }.filter { it > 0 }.maxOrNull()
    val distanceLogs = logs.filter { (it.distanceM ?: 0.0) > 0.0 }
    val distanceM = distanceLogs.sumOf { it.distanceM ?: 0.0 }.takeIf { distanceLogs.isNotEmpty() }
    val runSeconds = distanceLogs.mapNotNull { it.timeSec?.takeIf { seconds -> seconds > 0 } }
    val runTimeSec = runSeconds.sum().takeIf { runSeconds.isNotEmpty() }
    return ExerciseSession(
      date = date,
      workoutId = record.id,
      topKg = weighed.maxOfOrNull { it.first },
      volumeKg = weighed.sumOf { (kg, reps) -> kg * reps },
      totalReps = logs.sumOf { it.reps ?: 0 },
      maxBodyweightReps = maxBodyweightReps,
      maxHoldSec = maxHoldSec,
      distanceM = distanceM,
      runTimeSec = runTimeSec,
    )
  }

  private fun stats(exerciseId: String, timedSessions: List<TimedSession>): ExerciseStats {
    // Same-day sessions are ordered by completion time, not by the string workout id.
    val ordered =
      timedSessions
        .sortedWith(compareBy<TimedSession> { it.completedAt }.thenBy { it.session.workoutId })
        .map { it.session }
    val tops = ordered.mapNotNull { session -> session.topKg?.let { session.date to it } }
    val best = tops.maxByOrNull { it.second }
    // maxByOrNull keeps the first maximum; over the ascending list that is the earliest date.
    val bodyweightReps = ordered.mapNotNull { session ->
      session.maxBodyweightReps?.let { session.date to it }
    }
    val bestBodyweight = bodyweightReps.maxByOrNull { it.second }
    return ExerciseStats(
      exerciseId = exerciseId,
      sessions = ordered,
      bestTopKg = best?.second,
      bestTopKgDate = best?.first,
      trend = trend(tops.map { it.second }),
      bestBodyweightReps = bestBodyweight?.second,
      bestBodyweightRepsDate = bestBodyweight?.first,
    )
  }

  private fun trend(topKg: List<Double>): Trend? {
    if (topKg.size < 2) return null
    val recent = topKg.takeLast(TREND_BASELINE_SESSIONS + 1)
    val ratio = recent.last() / recent.dropLast(1).average()
    return when {
      ratio > UP_RATIO -> Trend.Up
      ratio < DOWN_RATIO -> Trend.Down
      else -> Trend.Flat
    }
  }
}
