package com.nullnumber1.aifit.core.model.history.summary

import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.model.history.isRunSession
import com.nullnumber1.aifit.core.model.history.runSessionLog
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.ZoneId
import kotlin.time.Instant

private const val METERS_PER_KM = 1_000.0
private val HALF_KM = BigDecimal("0.5")

/**
 * One logged result of a repeated run in a completed session. [completedAt] is the completion clock
 * (or the creation clock when completion is absent) and orders runs logged on the same date.
 */
data class RepeatedRunEntry(
  val date: LocalDate,
  val completedAt: Instant,
  val workoutId: String,
  val timeSec: Int,
)

/**
 * A named place and a distance bucket repeated in at least two completed run sessions; entries
 * ascend by completion time. Distances round to half a kilometer, so 4.8 km and 5.1 km both read as
 * 5 km (F13). Runs without a place id never enter a group.
 */
data class RepeatedRun(
  val placeId: String,
  val roundedDistanceKm: Double,
  val entries: List<RepeatedRunEntry>,
) {
  /** Last result by completion clock; entries are sorted when the group is built. */
  val latest: RepeatedRunEntry
    get() = entries.last()

  /** Fastest result of the group, independent of its date. */
  val best: RepeatedRunEntry
    get() = entries.minBy { it.timeSec }
}

private data class RunKey(val placeId: String, val halfKilometers: Int)

/**
 * Repeated run session groups ordered by the completion clock of the latest result descending, then
 * by place and distance. Timed runs with a named place and a finite distance only.
 */
internal fun repeatedRuns(records: List<WorkoutRecord>, zone: ZoneId): List<RepeatedRun> {
  val entriesByKey = mutableMapOf<RunKey, MutableList<RepeatedRunEntry>>()
  records
    .filter { it.status == WorkoutStatus.Completed && it.isRunSession() }
    .forEach { record ->
      val placeId = record.placeId?.takeIf { it.isNotBlank() } ?: return@forEach
      val log = record.runSessionLog() ?: return@forEach
      val distanceM = log.distanceM?.takeIf { it.isFinite() && it > 0 } ?: return@forEach
      val timeSec = log.timeSec?.takeIf { it > 0 } ?: return@forEach
      val key = RunKey(placeId, halfKilometers(distanceM / METERS_PER_KM))
      entriesByKey
        .getOrPut(key) { mutableListOf() }
        .add(
          RepeatedRunEntry(
            completedDate(record, zone),
            record.completedAt ?: record.createdAt,
            record.id,
            timeSec,
          ),
        )
    }
  return entriesByKey
    .filter { (_, entries) -> entries.map { it.workoutId }.toSet().size >= 2 }
    .map { (key, entries) ->
      RepeatedRun(
        placeId = key.placeId,
        roundedDistanceKm = key.halfKilometers * HALF_KM.toDouble(),
        entries =
          entries.sortedWith(
            compareBy<RepeatedRunEntry> { it.completedAt }.thenBy { it.workoutId },
          ),
      )
    }
    .sortedWith(
      compareByDescending<RepeatedRun> { it.latest.completedAt }
        .thenBy { it.placeId }
        .thenBy { it.roundedDistanceKm },
    )
}

/** Nearest half kilometer, with .5 rounding up; never zero for a positive logged distance. */
private fun halfKilometers(distanceKm: Double): Int =
  BigDecimal.valueOf(distanceKm).divide(HALF_KM, 0, RoundingMode.HALF_UP).toInt().coerceAtLeast(1)
