package com.nullnumber1.aifit.core.ui.label

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.ui.R
import kotlin.time.Duration

private const val SECONDS_PER_MINUTE = 60

/** One number with its unit word inside a single `DoseChip` ("1 min" + "30 s rest"). */
@Immutable
data class DoseSegment(
  val value: String,
  val unit: String,
  /** The unit reads before the number ("RPE 7"). */
  val unitFirst: Boolean = false,
)

/**
 * One dose measure shown as a single chip or tile ("8 reps", "1 min 30 s rest"). Screens never glue
 * measures into a sentence with "×" or "/" (DESIGN.md, "Data and numbers").
 */
@Immutable
data class DosePart(
  val value: String,
  val unit: String,
  val unitFirst: Boolean = false,
  /** Further number+unit pairs of the same measure, e.g. seconds after whole minutes. */
  val followers: List<DoseSegment> = emptyList(),
  /** Text after every pair, e.g. "per km" for pace; never a number or a separator. */
  val qualifier: String = "",
) {
  internal val segments: List<DoseSegment>
    get() = listOf(DoseSegment(value, unit, unitFirst)) + followers

  /** The qualifier with its leading space, or nothing when absent. */
  internal val qualifierText: String
    get() = if (qualifier.isEmpty()) "" else " $qualifier"

  /**
   * One spoken phrase for the whole chip, so TalkBack never splits a duration. [valuePattern] comes
   * from a string resource: a translation can put the unit before the number.
   */
  internal fun spoken(valuePattern: String = DEFAULT_VALUE_PATTERN): String =
    segments.joinToString(" ") { segment ->
      if (segment.unitFirst) formatValueWithUnit(valuePattern, segment.unit, segment.value)
      else formatValueWithUnit(valuePattern, segment.value, segment.unit)
    } + qualifierText
}

/**
 * Result of a metcon as separate dose chips plus a time-cap flag for a status badge. Rounds and
 * extra reps are separate parts; a partial minute reads as minutes and seconds in separate parts.
 * No clock colons: DESIGN.md reserves "m:ss" for live timers.
 */
@Immutable data class MetconResultParts(val parts: List<DosePart>, val capped: Boolean)

/** Prescribed dose of one [Item] as separate parts, in reading order; empty when there is none. */
@Composable
fun doseParts(item: Item): List<DosePart> {
  val sets = item.sets?.let { count(it, R.plurals.dose_unit_sets) }
  val reps = item.reps?.let { count(it, R.plurals.dose_unit_reps) }
  val time =
    item.timeSec?.let { durationPart(it, R.string.dose_unit_seconds, R.string.dose_unit_minutes) }
  val distance =
    item.distanceM?.let { DosePart(it.toString(), stringResource(R.string.dose_unit_meters)) }
  val calories = item.calories?.let { count(it, R.plurals.dose_unit_calories) }
  val load = item.load?.let { loadPart(it) }
  val rest =
    item.restSec?.let {
      durationPart(it, R.string.dose_unit_seconds_rest, R.string.dose_unit_minutes_rest)
    }
  return listOfNotNull(sets, reps, time, distance, calories, load, rest)
}

/**
 * The prescribed dose as one summary line, built from the very parts the list chips use. Empty when
 * the item has no dose; no clock colons or multiplication signs enter the text.
 */
@Composable
fun doseText(item: Item): String? {
  val pattern = stringResource(R.string.value_with_unit)
  return doseParts(item).takeIf { it.isNotEmpty() }?.joinToString(", ") { it.spoken(pattern) }
}

/** One set's dose as separate parts in reading order; empty for a bodyweight-only set. */
@Composable
fun doseParts(kg: Double?, reps: Int?): List<DosePart> =
  listOfNotNull(
    kg?.let { DosePart(formatNumber(it), stringResource(R.string.dose_unit_kg)) },
    reps?.let { DosePart(it.toString(), pluralStringResource(R.plurals.dose_unit_reps, it)) },
  )

/**
 * One completed set's fact as separate parts in reading order: weight, reps, time. Time reads in
 * seconds unless the whole duration is an exact number of minutes; unlike [durationPart], a partial
 * minute is not split into a second chip.
 */
@Composable
fun setFactParts(kg: Double?, reps: Int?, timeSec: Int?): List<DosePart> =
  listOfNotNull(
    kg?.let { DosePart(formatNumber(it), stringResource(R.string.dose_unit_kg)) },
    reps?.let { count(it, R.plurals.dose_unit_reps) },
    timeSec?.let { duration(it, R.string.dose_unit_seconds, R.string.dose_unit_minutes) },
  )

/**
 * Live countdown as separate number-and-unit parts: less than a minute reads as seconds, a whole
 * number of minutes drops the seconds, and anything else reads as minutes plus seconds. The clock
 * face rolls the numbers and shows each unit as a caption, never as a colon-joined string.
 */
@Composable
fun remainingParts(remaining: Duration): List<DosePart> = clockDoseParts(clockParts(remaining))

/**
 * Live count-up as separate number-and-unit parts. Seconds are shown only once fully elapsed, so
 * the face and the spoken description agree with [elapsedClockParts].
 */
@Composable
fun elapsedParts(elapsed: Duration): List<DosePart> = clockDoseParts(elapsedClockParts(elapsed))

@Composable
private fun clockDoseParts(parts: ClockParts): List<DosePart> =
  when {
    parts.minutes == 0 ->
      listOf(DosePart(parts.seconds.toString(), stringResource(R.string.timer_unit_seconds)))
    parts.seconds == 0 ->
      listOf(DosePart(parts.minutes.toString(), stringResource(R.string.timer_unit_minutes)))
    else ->
      listOf(
        DosePart(parts.minutes.toString(), stringResource(R.string.timer_unit_minutes)),
        DosePart(parts.seconds.toString(), stringResource(R.string.timer_unit_seconds)),
      )
  }

/**
 * Spoken remaining time of a live countdown, with the same phrases the timer ring announces.
 * TalkBack hears one phrase instead of separate digits and units.
 */
@Composable
fun remainingSpoken(remaining: Duration): String {
  val parts = clockParts(remaining)
  val seconds = pluralStringResource(R.plurals.timer_ring_seconds, parts.seconds, parts.seconds)
  return if (parts.minutes == 0) {
    stringResource(R.string.timer_ring_remaining_seconds, seconds)
  } else {
    stringResource(
      R.string.timer_ring_remaining,
      pluralStringResource(R.plurals.timer_ring_minutes, parts.minutes, parts.minutes),
      seconds,
    )
  }
}

/**
 * Spoken elapsed time of a count-up timer, with the same phrases the timer ring announces. TalkBack
 * hears one phrase instead of separate digits and units.
 */
@Composable
fun elapsedSpoken(elapsed: Duration): String {
  val parts = elapsedClockParts(elapsed)
  val seconds = pluralStringResource(R.plurals.timer_ring_seconds, parts.seconds, parts.seconds)
  return if (parts.minutes == 0) {
    stringResource(R.string.timer_ring_elapsed_seconds, seconds)
  } else {
    stringResource(
      R.string.timer_ring_elapsed,
      pluralStringResource(R.plurals.timer_ring_minutes, parts.minutes, parts.minutes),
      seconds,
    )
  }
}

/** Clock parameters of a timed block as parts; empty for formats without a clock (sets, flow). */
@Composable
fun timerParts(format: BlockFormat, timer: TimerSpec): List<DosePart> =
  when (format) {
    BlockFormat.Amrap ->
      listOfNotNull(
        timer.durationSec?.let {
          durationPart(it, R.string.dose_unit_seconds, R.string.dose_unit_minutes)
        },
      )
    BlockFormat.Emom ->
      listOfNotNull(
        timer.rounds?.let { count(it, R.plurals.dose_unit_rounds) },
        timer.intervalSec?.let {
          durationPart(it, R.string.timer_unit_seconds_each, R.string.timer_unit_minutes_each)
        },
      )
    BlockFormat.ForTime ->
      listOfNotNull(
        timer.timeCapSec?.let {
          durationPart(it, R.string.timer_unit_seconds_cap, R.string.timer_unit_minutes_cap)
        },
      )
    BlockFormat.Intervals,
    BlockFormat.Tabata ->
      listOfNotNull(
        timer.rounds?.let { count(it, R.plurals.dose_unit_rounds) },
        timer.workSec?.let {
          durationPart(it, R.string.timer_unit_seconds_work, R.string.timer_unit_minutes_work)
        },
        timer.restSec?.let {
          durationPart(it, R.string.dose_unit_seconds_rest, R.string.dose_unit_minutes_rest)
        },
      )
    BlockFormat.Sets,
    BlockFormat.Flow -> emptyList()
  }

@Composable
private fun count(value: Int, plural: Int): DosePart =
  DosePart(value.toString(), pluralStringResource(plural, value))

/** Whole minutes read as minutes ("4 min"), everything else as seconds ("255 s"). */
@Composable
private fun duration(seconds: Int, secondsUnit: Int, minutesUnit: Int): DosePart =
  if (seconds >= SECONDS_PER_MINUTE && seconds % SECONDS_PER_MINUTE == 0) {
    DosePart((seconds / SECONDS_PER_MINUTE).toString(), stringResource(minutesUnit))
  } else {
    DosePart(seconds.toString(), stringResource(secondsUnit))
  }

/**
 * Duration with unit words and no clock colons, as a single part: whole minutes read as minutes
 * ("10 min"), other values as minutes plus seconds in the same part ("40 s", "1 min 30 s").
 * [secondsUnit] carries the qualifier of the field ("s rest", "s work", "s cap", "s each").
 */
@Composable
internal fun durationPart(seconds: Int, secondsUnit: Int, minutesUnit: Int): DosePart {
  val minutes = seconds / SECONDS_PER_MINUTE
  val remainder = seconds % SECONDS_PER_MINUTE
  return when {
    seconds < SECONDS_PER_MINUTE -> DosePart(seconds.toString(), stringResource(secondsUnit))
    remainder == 0 -> DosePart(minutes.toString(), stringResource(minutesUnit))
    else ->
      DosePart(
        minutes.toString(),
        stringResource(R.string.dose_unit_minutes),
        followers = listOf(DoseSegment(remainder.toString(), stringResource(secondsUnit))),
      )
  }
}

/**
 * Running pace as minutes and seconds with unit words, then [qualifier] ("per km"), without the
 * clock colon reserved for live timers and time inputs (DESIGN.md, "Data and numbers").
 */
@Composable
fun pacePart(secondsPerKm: Long, qualifier: String): DosePart =
  DosePart(
    (secondsPerKm / SECONDS_PER_MINUTE).toString(),
    stringResource(R.string.dose_unit_minutes),
    followers =
      listOf(
        DoseSegment(
          (secondsPerKm % SECONDS_PER_MINUTE).toString(),
          stringResource(R.string.dose_unit_seconds),
        ),
      ),
    qualifier = qualifier,
  )

@Composable
private fun loadPart(load: Load): DosePart? {
  val kg = load.kg
  val rpe = load.rpe
  val percent1rm = load.percent1rm
  return when {
    kg != null -> DosePart(formatNumber(kg), stringResource(R.string.dose_unit_kg))
    rpe != null ->
      DosePart(formatNumber(rpe), stringResource(R.string.dose_unit_rpe), unitFirst = true)
    percent1rm != null ->
      DosePart(formatNumber(percent1rm), stringResource(R.string.dose_unit_percent_1rm))
    else -> null
  }
}
