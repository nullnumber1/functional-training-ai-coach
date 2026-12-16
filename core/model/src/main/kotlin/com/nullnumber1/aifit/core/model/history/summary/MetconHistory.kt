package com.nullnumber1.aifit.core.model.history.summary

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.model.resolveExerciseId
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId

/** One logged result of a metcon in a completed workout. */
data class MetconEntry(
  val date: LocalDate,
  val workoutId: String,
  val result: MetconResult,
)

/**
 * A metcon format and setup repeated in at least two completed workouts; entries ascend by date.
 */
data class MetconHistory(
  val key: String,
  val format: BlockFormat,
  val exerciseIds: List<String>,
  val entries: List<MetconEntry>,
)

/** Formats whose timed setup identifies a repeatable metcon (F13); sets and flow are excluded. */
private val REPEATABLE_FORMATS =
  setOf(
    BlockFormat.Amrap,
    BlockFormat.ForTime,
    BlockFormat.Emom,
    BlockFormat.Intervals,
    BlockFormat.Tabata,
  )

private data class MetconItemKey(
  val id: String,
  val reps: Int?,
  val distanceM: Int?,
  val calories: Int?,
  val timeSec: Int?,
  val load: Load?,
) {
  /** Exercise, reps, distance, calories, time and load in fixed positions; "-" means not set. */
  fun asString(): String {
    val parts = buildList {
      load?.kg?.let { add("${number(it)}kg") }
      load?.rpe?.let { add("rpe ${number(it)}") }
      load?.percent1rm?.let { add("${number(it)}%1rm") }
    }
    val loadKey = if (parts.isEmpty()) "-" else parts.joinToString("+")
    return "${id}x${reps ?: "-"}/d${distanceM ?: "-"}/c${calories ?: "-"}/" +
      "t${timeSec ?: "-"}/$loadKey"
  }
}

private data class KeyInfo(val format: BlockFormat, val exerciseIds: List<String>)

/**
 * Stable key of a metcon setup: serial format name, all timer fields in a fixed order and position
 * strings in plan order. A position carries its exercise, reps, distance, calories, time and load;
 * a missing field is written as "-" so different dosages never share a key.
 */
internal fun metconKey(block: Block): String {
  val timer = block.timer
  val fields =
    listOf(
        "d" to timer.durationSec,
        "c" to timer.timeCapSec,
        "i" to timer.intervalSec,
        "w" to timer.workSec,
        "r" to timer.restSec,
        "n" to timer.rounds,
      )
      .joinToString(",") { (name, value) -> "$name=${value?.toString() ?: "-"}" }
  val items = metconItems(block).joinToString(",") { it.asString() }
  return "${formatName(block.format)}|$fields|$items"
}

/** Distinct exercise identifiers of the setup, sorted; new exercises use the "new:" prefix. */
internal fun metconExerciseIds(block: Block): List<String> =
  metconItems(block).map { it.id }.distinct().sorted()

/** Repeating metcons, ordered by the date of the latest result descending, then by key. */
internal fun metconHistories(records: List<WorkoutRecord>, zone: ZoneId): List<MetconHistory> {
  val entriesByKey = mutableMapOf<String, MutableList<MetconEntry>>()
  val infoByKey = mutableMapOf<String, KeyInfo>()
  records
    .filter { it.status == WorkoutStatus.Completed }
    .forEach { record ->
      val date = completedDate(record, zone)
      record.metconResults.forEach { result ->
        val block = record.plan.blocks.getOrNull(result.blockIndex) ?: return@forEach
        if (block.kind != BlockKind.Metcon || block.format !in REPEATABLE_FORMATS) return@forEach
        val key = metconKey(block)
        infoByKey.putIfAbsent(key, KeyInfo(block.format, metconExerciseIds(block)))
        entriesByKey.getOrPut(key) { mutableListOf() }.add(MetconEntry(date, record.id, result))
      }
    }
  return entriesByKey
    .filter { (_, entries) -> entries.map { it.workoutId }.toSet().size >= 2 }
    .map { (key, entries) ->
      val info = infoByKey.getValue(key)
      val ordered = entries.sortedWith(compareBy<MetconEntry> { it.date }.thenBy { it.workoutId })
      MetconHistory(key, info.format, info.exerciseIds, ordered)
    }
    .sortedWith(compareByDescending<MetconHistory> { it.entries.last().date }.thenBy { it.key })
}

private fun metconItems(block: Block): List<MetconItemKey> =
  block.items.mapNotNull { item ->
    val id =
      item.exerciseId?.let(::resolveExerciseId)
        ?: item.newExercise?.let { "new:${it.name.lowercase()}" }
        ?: return@mapNotNull null
    MetconItemKey(id, item.reps, item.distanceM, item.calories, item.timeSec, item.load)
  }

/** Same number formatting as the load in PlanDiff, so the key stays readable in AI context. */
private fun number(value: Double): String =
  if (value.isNaN() || value.isInfinite()) {
    value.toString()
  } else {
    BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
  }

/**
 * The @SerialName value is read from the response contract so the key cannot drift from the JSON.
 */
private fun formatName(format: BlockFormat): String =
  BlockFormat.serializer().descriptor.getElementName(format.ordinal)
