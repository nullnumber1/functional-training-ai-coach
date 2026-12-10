package com.nullnumber1.aifit.core.model.history.summary

import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

private const val DEFAULT_WEEKS = 12

/** Number of completed workouts in a Monday-based week. */
data class WeeklyAttendance(val weekStart: LocalDate, val count: Int)

/**
 * Attendance for the [weeks] Monday-based weeks ending with the week that contains [today]. Exactly
 * [weeks] entries are returned in ascending order; weeks with no workouts have count 0. Only
 * completed workouts are counted, using their completion date converted to [zone].
 */
fun attendance(
  records: List<WorkoutRecord>,
  zone: ZoneId,
  today: LocalDate,
  weeks: Int = DEFAULT_WEEKS,
): List<WeeklyAttendance> {
  require(weeks > 0) { "attendance weeks must be positive, got $weeks" }
  val lastWeekStart = mondayOf(today)
  val firstWeekStart = lastWeekStart.minusWeeks((weeks - 1).toLong())
  val counts = mutableMapOf<LocalDate, Int>()
  records
    .filter { it.status == WorkoutStatus.Completed }
    .forEach { record ->
      val date = completedDate(record, zone)
      val weekStart = mondayOf(date)
      if (weekStart >= firstWeekStart) {
        counts.merge(weekStart, 1, Int::plus)
      }
    }
  return (0 until weeks).map { offset ->
    val weekStart = firstWeekStart.plusWeeks(offset.toLong())
    WeeklyAttendance(weekStart, counts[weekStart] ?: 0)
  }
}

private fun mondayOf(date: LocalDate): LocalDate = date.with(DayOfWeek.MONDAY)
