package com.nullnumber1.aifit.features.workout.log

import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.formatRunClock
import com.nullnumber1.aifit.core.ui.label.formatEditableNumber
import java.util.Locale
import kotlin.math.floor

private const val SECONDS_PER_MINUTE = 60
private const val SECONDS_PER_HOUR = 3_600

/** Unit of the manual distance field; the fact is always stored in meters. */
enum class RunDistanceUnit {
  Meters,
  Kilometers,
}

/**
 * Draft of the run entry sheet opened by a long press. Raw text is kept while editing so a comma,
 * an empty field or a half-written clock can be corrected; [distanceM] and [timeSec] are the parsed
 * values and [valid] says whether they can be saved. [locale] is the app language the draft number
 * is written in; the process default does not follow a language chosen in the app.
 */
data class RunLogState(
  val blockIndex: Int,
  val itemIndex: Int,
  val setIndex: Int,
  val unit: RunDistanceUnit = RunDistanceUnit.Kilometers,
  val distanceInput: String = "",
  val timeInput: String = "",
  val locale: Locale = Locale.ROOT,
) {
  val distanceM: Double?
    get() = parseDistance(distanceInput, unit)?.takeIf { it.isFinite() && it > 0 }

  val timeSec: Int?
    get() = parseTime(timeInput)?.takeIf { it > 0 }

  val valid: Boolean
    get() =
      blockIndex >= 0 && itemIndex >= 0 && setIndex >= 0 && distanceM != null && timeSec != null

  /** The fact written by Save, or null while the draft cannot be saved. */
  fun toLog(): SetLog? =
    if (!valid) null
    else
      SetLog(
        blockIndex = blockIndex,
        itemIndex = itemIndex,
        setIndex = setIndex,
        kg = null,
        reps = null,
        timeSec = timeSec,
        done = true,
        distanceM = distanceM,
      )

  companion object {
    /** Prefills a run row with its logged fact, or with the prescription when nothing is logged. */
    fun from(row: SetRowUi, locale: Locale): RunLogState {
      val distance = row.loggedDistanceM ?: row.plannedDistanceM
      val time = row.loggedTimeSec ?: row.plannedTimeSec
      return RunLogState(
        blockIndex = row.blockIndex,
        itemIndex = row.itemIndex,
        setIndex = row.setIndex,
        distanceInput =
          distance?.let { displayedDistance(it, RunDistanceUnit.Kilometers, locale) }.orEmpty(),
        timeInput = time?.let(::formatRunClock).orEmpty(),
        locale = locale,
      )
    }

    /** Empty entry of a free run, prefilled with the time the timer measured (F18). */
    fun freeRun(blockIndex: Int, elapsedSec: Int, locale: Locale): RunLogState =
      RunLogState(
        blockIndex = blockIndex,
        itemIndex = 0,
        setIndex = 0,
        timeInput = formatRunClock(elapsedSec),
        locale = locale,
      )

    // Raw input is edited, not a displayed chip: full precision survives a save, and both decimal
    // separators parse back to the same value.
    internal fun displayedDistance(
      distanceM: Double,
      unit: RunDistanceUnit,
      locale: Locale,
    ): String =
      formatEditableNumber(
        if (unit == RunDistanceUnit.Meters) distanceM else distanceM / METERS_PER_KM,
        locale,
      )

    private fun parseDistance(text: String, unit: RunDistanceUnit): Double? =
      text.trim().replace(',', '.').toDoubleOrNull()?.let {
        if (unit == RunDistanceUnit.Kilometers) it * METERS_PER_KM else it
      }

    private fun parseTime(text: String): Int? {
      val trimmed = text.trim()
      val long = LONG_CLOCK_PATTERN.matchEntire(trimmed)
      val clock = CLOCK_PATTERN.matchEntire(trimmed)
      return when {
        long != null -> {
          val (hours, minutes, seconds) = long.destructured
          hours.toInt() * SECONDS_PER_HOUR + minutes.toInt() * SECONDS_PER_MINUTE + seconds.toInt()
        }
        clock != null ->
          clock.groupValues[1].toIntOrNull()?.let { minutes ->
            clock.groupValues[2].toIntOrNull()?.let { seconds ->
              minutes * SECONDS_PER_MINUTE + seconds
            }
          }
        trimmed.all(Char::isDigit) && trimmed.isNotEmpty() -> trimmed.toIntOrNull()
        else -> null
      }
    }

    const val METERS_PER_KM = 1_000.0
    private val CLOCK_PATTERN = Regex("(\\d{1,3}):([0-5]?\\d)")
    private val LONG_CLOCK_PATTERN = Regex("""(\d{1,2}):([0-5]\d):([0-5]\d)""")
  }
}

/** Changes to the run entry draft; text events keep the raw input untouched. */
sealed interface RunLogEvent {
  data class DistanceChanged(val text: String) : RunLogEvent

  data class TimeChanged(val text: String) : RunLogEvent

  data class UnitChanged(val unit: RunDistanceUnit) : RunLogEvent
}

/** Pure reducer: a unit switch converts the visible number but keeps the stored meters. */
object RunLogReducer {
  fun reduce(state: RunLogState, event: RunLogEvent): RunLogState =
    when (event) {
      is RunLogEvent.DistanceChanged -> state.copy(distanceInput = event.text)
      is RunLogEvent.TimeChanged -> state.copy(timeInput = event.text)
      is RunLogEvent.UnitChanged ->
        if (event.unit == state.unit) state
        else
          state.copy(
            unit = event.unit,
            distanceInput =
              state.distanceM
                ?.let { RunLogState.displayedDistance(it, event.unit, state.locale) }
                .orEmpty(),
          )
    }
}

/** Whole seconds per kilometre; the caption with unit words lives in `core/ui/label`. */
object RunPace {
  fun secondsPerKm(distanceM: Double, timeSec: Int): Long? {
    if (!distanceM.isFinite() || distanceM <= 0 || timeSec <= 0) return null
    return floor(timeSec * RunLogState.METERS_PER_KM / distanceM).toLong()
  }
}
