package com.nullnumber1.aifit.core.ai.context

import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.summary.AttendanceBucket
import com.nullnumber1.aifit.core.model.history.summary.HistorySummary
import com.nullnumber1.aifit.core.model.history.summary.Trend
import com.nullnumber1.aifit.core.model.history.summary.placeBuckets
import java.math.BigDecimal
import java.math.RoundingMode
import kotlinx.serialization.serializer

/** Number of recent weeks broken down by place in the layer-2 summary. */
private const val ATTENDANCE_BY_PLACE_WEEKS = 4

/** Two recent weeks of running distance reported to the AI (§5.3). */
private const val RUNNING_WEEKS = 2

/** Renders exact layer-2 aggregates as compact lines (requirements §5.3). */
object HistorySummaryRenderer {
  fun render(summary: HistorySummary): String = buildList {
    add("Completed workouts: ${summary.completedCount}")
    add("Days since last workout: ${summary.daysSinceLastWorkout ?: "never"}")
    summary.exercises.forEach { stats ->
      val last = stats.last
      add(
        "${stats.exerciseId}: last ${last.date} top ${kg(last.topKg)} " +
          "vol ${kg(last.volumeKg)} reps ${last.totalReps}; " +
          "best ${kg(stats.bestTopKg)} on ${stats.bestTopKgDate ?: "-"}; " +
          "trend ${trend(stats.trend)}",
      )
    }
    summary.patterns.forEach { pattern ->
      val recency = pattern.daysSince?.let { "$it days ago" } ?: "never"
      add("${serialName(pattern.pattern)}: $recency")
    }
    summary.attendance.forEach { week -> add("${week.weekStart}: ${week.count}") }
    val recentWeeks = summary.attendance.takeLast(ATTENDANCE_BY_PLACE_WEEKS)
    val buckets = recentWeeks.flatMap { it.placeBuckets(summary.placeNames) }
    // One bucket in the whole window carries no information: the block is omitted entirely.
    if (buckets.map { it.placeId }.toSet().size > 1) {
      add("Attendance by place:")
      recentWeeks.forEach { week ->
        val weekBuckets = week.placeBuckets(summary.placeNames)
        val named =
          weekBuckets
            .filterNot { it.placeId == null }
            .sortedWith(
              compareByDescending<AttendanceBucket> { it.count }
                .thenBy { summary.placeNames.getValue(it.placeId!!) },
            )
        val none = weekBuckets.singleOrNull { it.placeId == null }
        val breakdown =
          (named.map { "${summary.placeNames.getValue(it.placeId!!)} ${it.count}" } +
              none?.let { listOf("no place ${it.count}") }.orEmpty())
            .joinToString(", ")
            .ifEmpty { "none" }
        add("${week.weekStart}: $breakdown")
      }
    }
    val recentRuns = summary.running.takeLast(RUNNING_WEEKS)
    if (recentRuns.any { it.distanceKm > 0.0 }) {
      val lastWeek = recentRuns.getOrNull(recentRuns.size - 2)?.distanceKm ?: 0.0
      add(
        "Running: ${km1(recentRuns.last().distanceKm)} km this week, ${km1(lastWeek)} km last week",
      )
    }
    summary.metcons.forEach { history ->
      val results = history.entries.joinToString("; ") { "${it.date} ${result(it.result)}" }
      add("${history.key}: $results")
    }
  }
    .joinToString("\n")

  /** Kilometers with one decimal, so a whole number still reads as a distance ("8.0 km"). */
  private fun km1(value: Double): String =
    BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP).toPlainString()

  private fun kg(value: Double?): String =
    value?.let { BigDecimal.valueOf(it).stripTrailingZeros().toPlainString() } ?: "-"

  private fun trend(value: Trend?): String =
    when (value) {
      Trend.Up -> "up"
      Trend.Flat -> "flat"
      Trend.Down -> "down"
      null -> "-"
    }

  private fun result(value: MetconResult): String =
    when {
      value.cappedOut -> "capped"
      value.rounds != null -> "${value.rounds}${value.extraReps?.let { "+$it" } ?: ""}"
      else -> value.timeSec?.toString() ?: "-"
    }
}

private inline fun <reified T : Enum<T>> serialName(value: T): String =
  serializer<T>().descriptor.getElementName(value.ordinal)
