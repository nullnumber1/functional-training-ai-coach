package com.nullnumber1.aifit.core.ai.context

import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.summary.AttendanceBucket
import com.nullnumber1.aifit.core.model.history.summary.ExerciseStats
import com.nullnumber1.aifit.core.model.history.summary.HistorySummary
import com.nullnumber1.aifit.core.model.history.summary.RepeatedRun
import com.nullnumber1.aifit.core.model.history.summary.Trend
import com.nullnumber1.aifit.core.model.history.summary.placeBuckets
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import kotlinx.serialization.serializer

/** Number of recent weeks broken down by place in the layer-2 summary. */
private const val ATTENDANCE_BY_PLACE_WEEKS = 4

/** Two recent weeks of running distance reported to the AI (§5.3). */
private const val RUNNING_WEEKS = 2

private const val SECONDS_PER_MINUTE = 60
private const val SECONDS_PER_HOUR = 3_600

/** Renders exact layer-2 aggregates as compact lines (requirements §5.3). */
object HistorySummaryRenderer {
  fun render(summary: HistorySummary): String = buildList {
    add("Completed workouts: ${summary.completedCount}")
    add("Days since last workout: ${summary.daysSinceLastWorkout ?: "never"}")
    summary.exercises.forEach { stats -> add(exerciseLine(stats)) }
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
      val results =
        history.entries.joinToString("; ") { "${it.date} ${result(history.format, it.result)}" }
      add("${history.key}: $results")
    }
    addAll(summary.repeatedRuns.map { run -> repeatedRunLine(summary, run) })
  }
    .joinToString("\n")

  /** One line per exercise: latest and best weight plus bodyweight, hold and run facts. */
  private fun exerciseLine(stats: ExerciseStats): String {
    val last = stats.last
    val extras = buildString {
      last.maxBodyweightReps?.let { append(" bodyweight max $it reps") }
      last.maxHoldSec?.let { append(" hold ${runTime(it)}") }
      last.distanceM?.let { distance ->
        append(" distance ${kg(distance)} m")
        last.runTimeSec?.let { append(" in ${runTime(it)}") }
      }
    }
    val bestBodyweight =
      stats.bestBodyweightReps
        ?.let { "; best bodyweight $it reps on ${stats.bestBodyweightRepsDate ?: "-"}" }
        .orEmpty()
    return "${stats.exerciseId}: last ${last.date} top ${kg(last.topKg)} " +
      "vol ${kg(last.volumeKg)} reps ${last.totalReps}$extras; " +
      "best ${kg(stats.bestTopKg)} on ${stats.bestTopKgDate ?: "-"}$bestBodyweight; " +
      "trend ${trend(stats.trend)}"
  }

  /** One line per repeated run: the place name, never its id, followed by latest and best times. */
  private fun repeatedRunLine(summary: HistorySummary, run: RepeatedRun): String {
    val place = summary.placeNames[run.placeId] ?: "no place"
    val distance = BigDecimal.valueOf(run.roundedDistanceKm).stripTrailingZeros().toPlainString()
    return String.format(
      Locale.US,
      "Repeated run %s %s km: latest %s, best %s",
      place,
      distance,
      runTime(run.latest.timeSec),
      runTime(run.best.timeSec),
    )
  }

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

  /** Unit words, never a clock colon: the AI context stays the same under every device locale. */
  private fun runTime(seconds: Int): String {
    val hours = seconds / SECONDS_PER_HOUR
    val minutes = seconds % SECONDS_PER_HOUR / SECONDS_PER_MINUTE
    val remainder = seconds % SECONDS_PER_MINUTE
    return when {
      seconds < SECONDS_PER_MINUTE -> String.format(Locale.US, "%d s", seconds)
      hours == 0 && remainder == 0 -> String.format(Locale.US, "%d min", minutes)
      hours == 0 -> String.format(Locale.US, "%d min %02d s", minutes, remainder)
      remainder == 0 -> String.format(Locale.US, "%d h %02d min", hours, minutes)
      else -> String.format(Locale.US, "%d h %02d min %02d s", hours, minutes, remainder)
    }
  }

  /**
   * A metcon score follows the format of its block: For Time is scored by time when it finished.
   */
  private fun result(format: BlockFormat, value: MetconResult): String =
    if (format == BlockFormat.ForTime) forTimeResult(value) else roundedResult(value)

  /** Capped means time was not reached; otherwise the measured time is the score. */
  private fun forTimeResult(value: MetconResult): String =
    when {
      value.cappedOut -> "capped"
      value.timeSec != null -> value.timeSec.toString()
      (value.rounds ?: 0) > 0 || (value.extraReps ?: 0) > 0 ->
        listOfNotNull(
            value.rounds?.toString(),
            value.extraReps?.takeIf { it > 0 }?.toString(),
          )
          .joinToString("+")
      else -> "-"
    }

  /** Rounds and extra reps, or time when rounds were not counted. */
  private fun roundedResult(value: MetconResult): String =
    when {
      value.cappedOut -> "capped"
      value.rounds != null -> "${value.rounds}${value.extraReps?.let { "+$it" } ?: ""}"
      else -> value.timeSec?.toString() ?: "-"
    }
}

private inline fun <reified T : Enum<T>> serialName(value: T): String =
  serializer<T>().descriptor.getElementName(value.ordinal)
