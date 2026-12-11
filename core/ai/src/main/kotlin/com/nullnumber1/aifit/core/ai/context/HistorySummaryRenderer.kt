package com.nullnumber1.aifit.core.ai.context

import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.summary.HistorySummary
import com.nullnumber1.aifit.core.model.history.summary.Trend
import java.math.BigDecimal
import kotlinx.serialization.serializer

/** Number of recent weeks broken down by place in the layer-2 summary. */
private const val ATTENDANCE_BY_PLACE_WEEKS = 4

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
    if (recentWeeks.isNotEmpty()) {
      add("Attendance by place:")
      recentWeeks.forEach { week ->
        val places =
          week.byPlace.entries
            .filter { it.value > 0 }
            .sortedWith(
              compareByDescending<Map.Entry<String, Int>> { it.value }
                .thenBy { summary.placeNames[it.key] ?: it.key },
            )
        val breakdown =
          if (places.isEmpty()) "none"
          else
            places.joinToString(", ") {
              "${summary.placeNames[it.key] ?: it.key} ${it.value}"
            }
        add("${week.weekStart}: $breakdown")
      }
    }
    summary.metcons.forEach { history ->
      val results = history.entries.joinToString("; ") { "${it.date} ${result(it.result)}" }
      add("${history.key}: $results")
    }
  }
    .joinToString("\n")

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
