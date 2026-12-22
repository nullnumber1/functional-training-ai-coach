package com.nullnumber1.aifit.features.history.progress

import com.nullnumber1.aifit.core.model.history.summary.Trend
import com.nullnumber1.aifit.core.ui.component.chart.ChartPoint
import com.nullnumber1.aifit.core.ui.label.DEFAULT_VALUE_PATTERN
import com.nullnumber1.aifit.core.ui.label.formatNumber
import com.nullnumber1.aifit.core.ui.label.formatValueWithUnit
import com.nullnumber1.aifit.features.history.PlaceLabel
import java.util.Locale
import kotlin.math.roundToInt

/** Spoken chart summary (lowest, highest, latest) for the `LineChart` content description. */
internal fun chartSummary(points: List<ChartPoint>, label: (Float) -> String): List<String>? {
  val values = points.map { it.value }.filter { it.isFinite() }
  if (values.isEmpty()) return null
  return listOf(label(values.min()), label(values.max()), label(values.last()))
}

/** Number of weeks in the attendance window shown by the chart. */
internal const val ATTENDANCE_WEEKS = 12

/**
 * Latest weeks in ascending order, always [ATTENDANCE_WEEKS] long. Missing older weeks become zero
 * bars with no label, so one logged workout never stretches into a single oversized bar.
 */
internal fun attendanceWindow(points: List<ChartPoint>): List<ChartPoint> {
  val recent = points.takeLast(ATTENDANCE_WEEKS)
  return List(ATTENDANCE_WEEKS - recent.size) { ChartPoint("", 0f) } + recent
}

private const val REPS_SCALE = 100
private const val SECONDS_PER_MINUTE = 60

/** Count of completed workouts at one named place in a week shown by the attendance chart. */
data class AttendancePlaceCountUi(val place: PlaceLabel, val key: String, val count: Float)

/**
 * Attendance of one week split by place; [label] matches the corresponding chart point. [noPlace]
 * counts workouts with no known place; they stay in the bar but never get a legend entry.
 */
data class AttendanceWeekUi(
  val label: String,
  val byPlace: List<AttendancePlaceCountUi>,
  val noPlace: Int = 0,
)

/** One key lift: [topKg] and [volumeKg] points ascend by date, [trend] describes the top set. */
data class ExerciseProgressUi(
  val exerciseId: String,
  val name: String,
  val topKg: List<ChartPoint>,
  val volumeKg: List<ChartPoint>,
  val trend: Trend?,
)

/**
 * Scoring of a repeated metcon. A `RoundsAndReps` point encodes rounds and extra reps as `rounds +
 * extraReps / 100` (5 rounds and 12 reps -> 5.12f); `Seconds` stores whole seconds.
 */
enum class MetconUnit {
  RoundsAndReps,
  Seconds,
  Rounds,
}

/**
 * Singular and plural forms of a unit word, resolved from `core/ui` plurals in the composable. Zero
 * uses the plural form, as English `pluralStringResource` does.
 */
internal data class UnitWords(val one: String, val other: String) {
  fun of(count: Int): String = if (count == 1) one else other
}

/**
 * Drawn label of one point, e.g. "5 rounds 12 reps", "4 min", "255 s" or "5 rounds"; unit words and
 * [valuePattern] come from resources. Rounds and extra reps are spoken as words, never as "5+12".
 */
internal fun MetconUnit.formatValue(
  value: Float,
  minutesUnit: String,
  secondsUnit: String,
  roundsWords: UnitWords,
  repsWords: UnitWords,
  valuePattern: String = DEFAULT_VALUE_PATTERN,
): String =
  when (this) {
    MetconUnit.RoundsAndReps -> {
      val rounds = value.toInt()
      val reps = ((value - rounds) * REPS_SCALE).roundToInt()
      val roundsText = formatValueWithUnit(valuePattern, rounds.toString(), roundsWords.of(rounds))
      if (reps == 0) roundsText
      else
        formatValueWithUnit(
          valuePattern,
          roundsText,
          formatValueWithUnit(valuePattern, reps.toString(), repsWords.of(reps)),
        )
    }
    // The `duration` rule of core/ui/label/DoseParts: whole minutes as minutes, else seconds.
    MetconUnit.Seconds -> {
      val total = value.roundToInt()
      if (total >= SECONDS_PER_MINUTE && total % SECONDS_PER_MINUTE == 0) {
        formatValueWithUnit(valuePattern, (total / SECONDS_PER_MINUTE).toString(), minutesUnit)
      } else {
        formatValueWithUnit(valuePattern, total.toString(), secondsUnit)
      }
    }
    MetconUnit.Rounds -> {
      val count = value.roundToInt()
      formatValueWithUnit(valuePattern, count.toString(), roundsWords.of(count))
    }
  }

/** One exercise of a metcon: the catalog id its technique opens by and the shown name. */
data class MetconExerciseUi(val exerciseId: String, val name: String)

/**
 * One repeated metcon: [key] is its stable setup key, [formatLabel] is a status badge above
 * [exercises], whose names headline the chart; each name opens its technique.
 */
data class MetconProgressUi(
  val key: String,
  val formatLabel: String,
  val exercises: List<MetconExerciseUi>,
  val unit: MetconUnit,
  val points: List<ChartPoint>,
)

/**
 * One repeated run card: [points] are finish times by date, ascending; [key] is stable in a list.
 */
data class RepeatedRunUi(
  val key: String,
  val place: PlaceLabel,
  val distanceKm: Float,
  val points: List<ChartPoint>,
  val latestSec: Int,
  val bestSec: Int,
)

/**
 * Running section of the progress screen (F13). [distanceByWeek] holds kilometers with one decimal,
 * matching the layer-2 summary; [pace] holds seconds per kilometer per week; [repeated] holds the
 * cards for timed runs repeated at one place over the same rounded distance.
 */
data class RunningProgressUi(
  val distanceByWeek: List<ChartPoint>,
  val pace: List<ChartPoint>,
  val repeated: List<RepeatedRunUi> = emptyList(),
)

/**
 * Spoken and drawn weekly distance, e.g. "12.4 km" or "0.4 km" (F13). The number goes through the
 * shared formatter, so a Float never leaks its binary tail and the value matches layer 2.
 */
internal fun distanceLabel(
  kilometers: Float,
  kmUnit: String,
  locale: Locale,
  valuePattern: String = DEFAULT_VALUE_PATTERN,
): String =
  formatValueWithUnit(
    valuePattern,
    formatNumber(kilometers.toString().toDouble(), locale),
    kmUnit,
  )

/** Distance in a wrapped title: a non-breaking space keeps the number attached to its unit. */
internal fun titleDistanceLabel(
  kilometers: Float,
  kmUnit: String,
  locale: Locale,
  valuePattern: String = DEFAULT_VALUE_PATTERN,
): String = distanceLabel(kilometers, kmUnit, locale, valuePattern).replace(' ', '\u00A0')

/**
 * Spoken and drawn pace label, e.g. "5 min 32 s per km". Seconds and minutes are separate units, so
 * no punctuation is used as a separator (F13).
 */
internal fun RunningProgressUi.paceLabel(
  secondsPerKm: Float,
  minutesUnit: String,
  secondsUnit: String,
  perKmUnit: String,
  valuePattern: String = DEFAULT_VALUE_PATTERN,
): String {
  val total = secondsPerKm.roundToInt().coerceAtLeast(0)
  val minutes = total / SECONDS_PER_MINUTE
  val seconds = total % SECONDS_PER_MINUTE
  val minutesText = formatValueWithUnit(valuePattern, minutes.toString(), minutesUnit)
  val secondsText = formatValueWithUnit(valuePattern, seconds.toString(), secondsUnit)
  val duration = formatValueWithUnit(valuePattern, minutesText, secondsText)
  return formatValueWithUnit(valuePattern, duration, perKmUnit)
}

/** Immutable state of the progress screen (F13); the host owns the data and the callbacks. */
sealed interface ProgressUiState {
  data object Loading : ProgressUiState

  /** No completed workouts yet: there is nothing to chart. */
  data object Empty : ProgressUiState

  /** Reading the history failed (layout standard: loading, empty and error states). */
  data object Error : ProgressUiState

  data class Content(
    val attendance: List<ChartPoint>,
    /** Per-week place breakdown aligned with [attendance] by week caption. */
    val attendanceByPlace: List<AttendanceWeekUi> = emptyList(),
    val exercises: List<ExerciseProgressUi>,
    val selectedExerciseId: String?,
    val metcons: List<MetconProgressUi>,
    /** Null when there are no runs, so the whole section stays hidden. */
    val running: RunningProgressUi? = null,
  ) : ProgressUiState
}
