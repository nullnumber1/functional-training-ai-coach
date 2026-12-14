package com.nullnumber1.aifit.features.workout.log

import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.formatRunClock
import com.nullnumber1.aifit.core.model.history.parseRunClock
import com.nullnumber1.aifit.core.ui.label.formatEditableNumber
import java.util.Locale
import kotlin.math.floor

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

    // The clock syntax is shared with the debrief editor. A bare number stays a valid shorthand for
    // seconds in the run log only.
    private fun parseTime(text: String): Int? =
      parseRunClock(text)
        ?: text.trim().takeIf { it.isNotEmpty() && it.all(Char::isDigit) }?.toIntOrNull()

    const val METERS_PER_KM = 1_000.0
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
