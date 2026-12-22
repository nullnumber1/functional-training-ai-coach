package com.nullnumber1.aifit.features.history.vm

import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.history.summary.ExerciseStats
import com.nullnumber1.aifit.core.model.history.summary.HistorySummary
import com.nullnumber1.aifit.core.model.history.summary.MetconHistory
import com.nullnumber1.aifit.core.model.history.summary.placeBuckets
import com.nullnumber1.aifit.core.ui.component.chart.ChartPoint
import com.nullnumber1.aifit.core.ui.label.AppDateFormatter
import com.nullnumber1.aifit.features.history.progress.AttendancePlaceCountUi
import com.nullnumber1.aifit.features.history.progress.AttendanceWeekUi
import com.nullnumber1.aifit.features.history.progress.ExerciseProgressUi
import com.nullnumber1.aifit.features.history.progress.MetconExerciseUi
import com.nullnumber1.aifit.features.history.progress.MetconProgressUi
import com.nullnumber1.aifit.features.history.progress.MetconUnit
import com.nullnumber1.aifit.features.history.progress.ProgressUiState
import com.nullnumber1.aifit.features.history.progress.RepeatedRunUi
import com.nullnumber1.aifit.features.history.progress.RunningProgressUi
import com.nullnumber1.aifit.features.history.progress.attendanceWindow
import java.math.BigDecimal
import java.math.RoundingMode

private const val MAX_KEY_EXERCISES = 6
private const val MAX_REPEATED_RUNS = 5
private const val MIN_WEIGHTED_SESSIONS = 2
private const val REPS_SCALE = 100f

/** A repeated metcon before the Route resolves the resource-backed format name (F13). */
data class MetconVm(
  val key: String,
  val format: BlockFormat,
  val exercises: List<MetconExerciseUi>,
  val unit: MetconUnit,
  val points: List<ChartPoint>,
)

/**
 * Immutable connected state of the progress screen. Format names live in resources, so the Route
 * turns this into [ProgressUiState] at the boundary to the stateless screen (as for #97).
 */
sealed interface ProgressVmState {
  data object Loading : ProgressVmState

  data object Empty : ProgressVmState

  /** Reading workouts or the catalog failed; the host's retryLoad restarts both. */
  data object Error : ProgressVmState

  data class Content(
    val attendance: List<ChartPoint>,
    val attendanceByPlace: List<AttendanceWeekUi> = emptyList(),
    val exercises: List<ExerciseProgressUi>,
    val selectedExerciseId: String?,
    val metcons: List<MetconVm>,
    val running: RunningProgressUi? = null,
  ) : ProgressVmState
}

/** Maps the layer-2 summary into charts; [names] resolves catalog ids for exercise captions. */
internal fun progressState(
  summary: HistorySummary,
  names: Map<String, String>,
  selectedId: String? = null,
  formatter: AppDateFormatter,
  placeTypes: Map<String, PlaceType> = emptyMap(),
): ProgressVmState {
  if (summary.completedCount == 0) return ProgressVmState.Empty
  val exercises = keyExercises(summary, names, formatter)
  return ProgressVmState.Content(
    attendance =
      summary.attendance.map { week ->
        ChartPoint(
          formatter.short(week.weekStart),
          week.count.toFloat(),
          formatter.month(week.weekStart),
        )
      },
    attendanceByPlace =
      summary.attendance.map { week ->
        val buckets = week.placeBuckets(summary.placeNames)
        AttendanceWeekUi(
          label = formatter.short(week.weekStart),
          byPlace =
            buckets.mapNotNull { bucket ->
              val id = bucket.placeId ?: return@mapNotNull null
              val place = placeLabelOf(id, summary.placeNames, placeTypes) ?: return@mapNotNull null
              AttendancePlaceCountUi(place, place.key, bucket.count.toFloat())
            },
          noPlace = buckets.singleOrNull { it.placeId == null }?.count ?: 0,
        )
      },
    exercises = exercises,
    selectedExerciseId =
      selectedId?.takeIf { id -> exercises.any { it.exerciseId == id } }
        ?: exercises.firstOrNull()?.exerciseId,
    metcons = summary.metcons.mapNotNull { metcon -> metconVm(metcon, names, formatter) },
    running = runningProgress(summary, formatter, placeTypes),
  )
}

/** Same one-decimal rule as the layer-2 summary, so a short run never rounds away to zero. */
private fun oneDecimalKm(distanceKm: Double): Float =
  BigDecimal.valueOf(distanceKm).setScale(1, RoundingMode.HALF_UP).toFloat()

/** A section exists when runs were logged; pace drops weeks without a time. */
private fun runningProgress(
  summary: HistorySummary,
  formatter: AppDateFormatter,
  placeTypes: Map<String, PlaceType>,
): RunningProgressUi? {
  // Repeated runs can exist even when the weekly window holds no run at all.
  val repeated =
    summary.repeatedRuns
      .sortedByDescending { it.latest.completedAt }
      .mapNotNull { run ->
        val place =
          placeLabelOf(run.placeId, summary.placeNames, placeTypes) ?: return@mapNotNull null
        RepeatedRunUi(
          key = "${run.placeId}|${run.roundedDistanceKm}",
          place = place,
          distanceKm = run.roundedDistanceKm.toFloat(),
          points = run.entries.map { ChartPoint(formatter.short(it.date), it.timeSec.toFloat()) },
          latestSec = run.latest.timeSec,
          bestSec = run.best.timeSec,
        )
      }
      // Drop unnamed places before the limit: they must not consume a visible card slot.
      .take(MAX_REPEATED_RUNS)
  if (summary.running.all { it.runs.isEmpty() } && repeated.isEmpty()) return null
  return RunningProgressUi(
    distanceByWeek =
      attendanceWindow(
        summary.running.map { week ->
          ChartPoint(
            formatter.short(week.weekStart),
            oneDecimalKm(week.distanceKm),
            formatter.month(week.weekStart),
          )
        },
      ),
    // F13 reports both distance and pace by week; weeks without a timed run are not plotted.
    pace =
      summary.running.mapNotNull { week ->
        week.paceSecPerKm?.let { ChartPoint(formatter.short(week.weekStart), it.toFloat()) }
      },
    repeated = repeated,
  )
}

private fun keyExercises(
  summary: HistorySummary,
  names: Map<String, String>,
  formatter: AppDateFormatter,
): List<ExerciseProgressUi> =
  summary.exercises
    .map { stats -> stats to stats.sessions.count { it.topKg != null } }
    .filter { (_, count) -> count >= MIN_WEIGHTED_SESSIONS }
    .sortedWith(
      compareByDescending<Pair<ExerciseStats, Int>> { it.second }.thenBy { it.first.exerciseId },
    )
    .take(MAX_KEY_EXERCISES)
    .map { (stats, _) ->
      ExerciseProgressUi(
        exerciseId = stats.exerciseId,
        // Empty means the catalog has no name: the screen fills the localized fallback, never the
        // id.
        name = names[stats.exerciseId].orEmpty(),
        topKg =
          stats.sessions.mapNotNull { session ->
            session.topKg?.let { ChartPoint(formatter.short(session.date), it.toFloat()) }
          },
        volumeKg =
          stats.sessions.map { session ->
            ChartPoint(formatter.short(session.date), session.volumeKg.toFloat())
          },
        trend = stats.trend,
      )
    }

/** Unchartable entries (missing result fields, timed out `for_time`) are not plotted. */
private fun metconVm(
  history: MetconHistory,
  names: Map<String, String>,
  formatter: AppDateFormatter,
): MetconVm? {
  val unit =
    when (history.format) {
      BlockFormat.Amrap -> MetconUnit.RoundsAndReps
      BlockFormat.ForTime -> MetconUnit.Seconds
      else -> MetconUnit.Rounds
    }
  val points =
    history.entries.mapNotNull { entry ->
      val value =
        when (unit) {
          MetconUnit.RoundsAndReps -> {
            val rounds = entry.result.rounds ?: return@mapNotNull null
            rounds + (entry.result.extraReps ?: 0) / REPS_SCALE
          }
          MetconUnit.Seconds -> {
            if (entry.result.cappedOut) return@mapNotNull null
            entry.result.timeSec?.toFloat() ?: return@mapNotNull null
          }
          MetconUnit.Rounds -> entry.result.rounds?.toFloat() ?: return@mapNotNull null
        }
      ChartPoint(formatter.short(entry.date), value)
    }
  if (points.isEmpty()) return null
  return MetconVm(
    key = history.key,
    format = history.format,
    exercises = history.exerciseIds.map { MetconExerciseUi(it, names[it].orEmpty()) },
    unit = unit,
    points = points,
  )
}

/**
 * Resolves the resource-backed format name and the fallback for unnamed exercises once, at the
 * screen boundary. The same [unknownExercise] fills a lift chip, its sheet title and its spoken
 * label, and the metcon headline, so a raw catalog id never reaches the screen.
 */
internal fun ProgressVmState.toUiState(
  formatLabels: Map<BlockFormat, String>,
  unknownExercise: String = "",
): ProgressUiState =
  when (this) {
    ProgressVmState.Loading -> ProgressUiState.Loading
    ProgressVmState.Empty -> ProgressUiState.Empty
    ProgressVmState.Error -> ProgressUiState.Error
    is ProgressVmState.Content ->
      ProgressUiState.Content(
        attendance = attendance,
        attendanceByPlace = attendanceByPlace,
        exercises = exercises.map { it.copy(name = it.name.ifEmpty { unknownExercise }) },
        selectedExerciseId = selectedExerciseId,
        running = running,
        metcons =
          metcons.map { metcon ->
            MetconProgressUi(
              key = metcon.key,
              formatLabel = formatLabels.getValue(metcon.format),
              exercises =
                metcon.exercises.map { it.copy(name = it.name.ifEmpty { unknownExercise }) },
              unit = metcon.unit,
              points = metcon.points,
            )
          },
      )
  }
