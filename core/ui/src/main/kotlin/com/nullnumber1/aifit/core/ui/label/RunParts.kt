package com.nullnumber1.aifit.core.ui.label

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.nullnumber1.aifit.core.ui.R

private const val RUN_SECONDS_PER_MINUTE = 60
internal const val RUN_SECONDS_PER_HOUR = 3_600

/**
 * Run time with unit words and no clock colons, as one part: under a minute in seconds ("45 s"),
 * under an hour in minutes and seconds ("45 min", "45 min 30 s"), from an hour on in hours and
 * two-digit minutes ("1 h 02 min", "1 h 02 min 05 s"). Plan and fact chips use the same text.
 */
@Composable
fun runTimePart(seconds: Int): DosePart {
  val hoursUnit = stringResource(R.string.dose_unit_hours)
  val minutesUnit = stringResource(R.string.dose_unit_minutes)
  val secondsUnit = stringResource(R.string.dose_unit_seconds)
  val hours = seconds / RUN_SECONDS_PER_HOUR
  val minutes = seconds % RUN_SECONDS_PER_HOUR / RUN_SECONDS_PER_MINUTE
  val remainder = seconds % RUN_SECONDS_PER_MINUTE
  return when {
    seconds < RUN_SECONDS_PER_MINUTE -> DosePart(seconds.toString(), secondsUnit)
    hours == 0 ->
      DosePart(
        minutes.toString(),
        minutesUnit,
        followers =
          if (remainder == 0) emptyList()
          else listOf(DoseSegment(remainder.toString(), secondsUnit)),
      )
    else ->
      DosePart(
        hours.toString(),
        hoursUnit,
        followers =
          listOfNotNull(
            DoseSegment(minutes.twoDigits(), minutesUnit),
            if (remainder == 0) null else DoseSegment(remainder.twoDigits(), secondsUnit),
          ),
      )
  }
}

private fun Int.twoDigits(): String = toString().padStart(2, '0')

/**
 * The same run time as [runTimePart] in one plain string, for chart axes drawn outside composition.
 * Unit words and [valuePattern] come from resources at the call site.
 */
fun runTimeLabel(
  seconds: Int,
  hoursUnit: String,
  minutesUnit: String,
  secondsUnit: String,
  valuePattern: String = DEFAULT_VALUE_PATTERN,
): String {
  val hours = seconds / RUN_SECONDS_PER_HOUR
  val minutes = seconds % RUN_SECONDS_PER_HOUR / RUN_SECONDS_PER_MINUTE
  val remainder = seconds % RUN_SECONDS_PER_MINUTE
  val pair: (String, String) -> String = { value, unit ->
    formatValueWithUnit(valuePattern, value, unit)
  }
  return when {
    seconds < RUN_SECONDS_PER_MINUTE -> pair(seconds.toString(), secondsUnit)
    hours == 0 -> {
      val whole = pair(minutes.toString(), minutesUnit)
      if (remainder == 0) whole else pair(whole, pair(remainder.toString(), secondsUnit))
    }
    else -> {
      val whole = pair(pair(hours.toString(), hoursUnit), pair(minutes.twoDigits(), minutesUnit))
      if (remainder == 0) whole else pair(whole, pair(remainder.twoDigits(), secondsUnit))
    }
  }
}

/**
 * Running pace as minutes and seconds with unit words, then [qualifier] ("per km"), without the
 * clock colon reserved for live timers and time inputs (DESIGN.md, "Data and numbers").
 */
@Composable
fun pacePart(secondsPerKm: Long, qualifier: String): DosePart =
  DosePart(
    (secondsPerKm / RUN_SECONDS_PER_MINUTE).toString(),
    stringResource(R.string.dose_unit_minutes),
    followers =
      listOf(
        DoseSegment(
          (secondsPerKm % RUN_SECONDS_PER_MINUTE).toString(),
          stringResource(R.string.dose_unit_seconds),
        ),
      ),
    qualifier = qualifier,
  )
