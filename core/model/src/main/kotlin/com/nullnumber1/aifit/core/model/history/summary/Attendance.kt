package com.nullnumber1.aifit.core.model.history.summary

import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

private const val DEFAULT_WEEKS = 12

/**
 * Number of completed workouts in a Monday-based week, split by the stored place id. [byPlace]
 * never has a null key: a workout without a place id is counted in [noPlace]. Ids that are absent
 * from the place catalog are folded into no place by [placeBuckets].
 */
data class WeeklyAttendance(
  val weekStart: LocalDate,
  val count: Int,
  val byPlace: Map<String, Int> = emptyMap(),
  val noPlace: Int = 0,
)

/** One bucket of a week's attendance; a null [placeId] means no place. */
data class AttendanceBucket(val placeId: String?, val count: Int)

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
  val byPlace = mutableMapOf<LocalDate, MutableMap<String, Int>>()
  val noPlace = mutableMapOf<LocalDate, Int>()
  records
    .filter { it.status == WorkoutStatus.Completed }
    .forEach { record ->
      val date = completedDate(record, zone)
      val weekStart = mondayOf(date)
      if (weekStart >= firstWeekStart) {
        counts.merge(weekStart, 1, Int::plus)
        val id = record.placeId?.takeIf { it.isNotBlank() }
        if (id == null) {
          noPlace.merge(weekStart, 1, Int::plus)
        } else {
          byPlace.getOrPut(weekStart) { mutableMapOf() }.merge(id, 1, Int::plus)
        }
      }
    }
  return (0 until weeks).map { offset ->
    val weekStart = firstWeekStart.plusWeeks(offset.toLong())
    WeeklyAttendance(
      weekStart,
      counts[weekStart] ?: 0,
      byPlace[weekStart] ?: emptyMap(),
      noPlace[weekStart] ?: 0,
    )
  }
}

/**
 * Named buckets first in the stable order of their display names, then one no-place bucket. Ids
 * absent from [placeNames] are folded into no place, so an unknown id never reaches a caller.
 */
fun WeeklyAttendance.placeBuckets(placeNames: Map<String, String>): List<AttendanceBucket> {
  val named =
    byPlace
      .filterKeys { it in placeNames }
      .toList()
      .sortedBy { (id, _) -> placeNames.getValue(id) }
      .map { (id, count) -> AttendanceBucket(id, count) }
  val none = noPlace + byPlace.filterKeys { it !in placeNames }.values.sum()
  return named + (if (none > 0) listOf(AttendanceBucket(null, none)) else emptyList())
}

internal fun mondayOf(date: LocalDate): LocalDate = date.with(DayOfWeek.MONDAY)
