package com.nullnumber1.aifit.core.model.history.summary

import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.model.history.isRunSession
import com.nullnumber1.aifit.core.model.history.runSessionLog
import java.time.LocalDate
import java.time.ZoneId

private const val METERS_PER_KM = 1_000.0

/**
 * One completed run in layer 2: the logged distance and an optional time. A run without time still
 * contributes distance, but has no pace to plot (F13, F18).
 */
data class RunEntry(
  val date: LocalDate,
  val distanceM: Double,
  val timeSec: Int?,
) {
  init {
    require(distanceM > 0) { "RunEntry requires a positive distance, got $distanceM" }
  }

  /** Seconds per kilometer; null when the run has no logged time. */
  val paceSecPerKm: Double?
    get() = timeSec?.takeIf { it > 0 }?.let { it / (distanceM / METERS_PER_KM) }
}

/** Running distance of one Monday-based week, together with its runs in ascending date order. */
data class WeeklyRunning(
  val weekStart: LocalDate,
  val distanceKm: Double,
  val runs: List<RunEntry>,
) {
  /**
   * Time-weighted pace of the week's timed runs in seconds per kilometer (F13). Runs without a
   * logged time contribute distance but not pace.
   */
  val paceSecPerKm: Double?
    get() {
      val timed = runs.filter { it.paceSecPerKm != null }
      val distanceM = timed.sumOf { it.distanceM }
      val timeSec = timed.sumOf { checkNotNull(it.timeSec) }
      return if (distanceM > 0 && timeSec > 0) timeSec / (distanceM / METERS_PER_KM) else null
    }
}

/**
 * Running distance by week over the same window as [attendance] (F13, §5.3). Only completed run
 * sessions count; a run inside a larger plan is not a run session. Weeks without runs are kept so
 * the chart has a stable axis.
 */
internal fun runningByWeek(
  records: List<WorkoutRecord>,
  zone: ZoneId,
  weekStarts: List<LocalDate>,
): List<WeeklyRunning> {
  val byWeek = mutableMapOf<LocalDate, MutableList<RunEntry>>()
  records
    .filter { it.status == WorkoutStatus.Completed && it.isRunSession() }
    .forEach { record ->
      val log = record.runSessionLog() ?: return@forEach
      val distanceM = log.distanceM?.takeIf { it > 0 } ?: return@forEach
      val date = completedDate(record, zone)
      val weekStart = mondayOf(date)
      if (weekStart in weekStarts) {
        byWeek.getOrPut(weekStart) { mutableListOf() }.add(RunEntry(date, distanceM, log.timeSec))
      }
    }
  return weekStarts.map { weekStart ->
    val runs = byWeek[weekStart].orEmpty().sortedBy { it.date }
    WeeklyRunning(weekStart, runs.sumOf { it.distanceM } / METERS_PER_KM, runs)
  }
}
