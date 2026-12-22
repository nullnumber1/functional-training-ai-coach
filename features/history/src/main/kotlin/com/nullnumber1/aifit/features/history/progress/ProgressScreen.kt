package com.nullnumber1.aifit.features.history.progress

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.history.summary.Trend
import com.nullnumber1.aifit.core.ui.R as CoreR
import com.nullnumber1.aifit.core.ui.component.BadgeTone
import com.nullnumber1.aifit.core.ui.component.BlockKindIcon
import com.nullnumber1.aifit.core.ui.component.EmptyState
import com.nullnumber1.aifit.core.ui.component.ErrorState
import com.nullnumber1.aifit.core.ui.component.FadeOverflowOrientation
import com.nullnumber1.aifit.core.ui.component.SectionHeader
import com.nullnumber1.aifit.core.ui.component.StatTile
import com.nullnumber1.aifit.core.ui.component.StatTileRow
import com.nullnumber1.aifit.core.ui.component.StatusBadge
import com.nullnumber1.aifit.core.ui.component.breakableAfterHyphens
import com.nullnumber1.aifit.core.ui.component.chart.ChartPoint
import com.nullnumber1.aifit.core.ui.component.chart.ChartSegment
import com.nullnumber1.aifit.core.ui.component.chart.LineChart
import com.nullnumber1.aifit.core.ui.component.chart.WeeklyBarChart
import com.nullnumber1.aifit.core.ui.component.entrance
import com.nullnumber1.aifit.core.ui.component.fadeOverflow
import com.nullnumber1.aifit.core.ui.component.island.IslandGroup
import com.nullnumber1.aifit.core.ui.component.island.IslandRow
import com.nullnumber1.aifit.core.ui.component.island.islandRowAnchor
import com.nullnumber1.aifit.core.ui.label.AppDateFormatter
import com.nullnumber1.aifit.core.ui.label.DosePart
import com.nullnumber1.aifit.core.ui.label.formatNumber
import com.nullnumber1.aifit.core.ui.label.formatValueWithUnit
import com.nullnumber1.aifit.core.ui.label.runTimeLabel
import com.nullnumber1.aifit.core.ui.label.runTimePart
import com.nullnumber1.aifit.core.ui.technique.TechniqueContent
import com.nullnumber1.aifit.core.ui.technique.TechniqueInfoButton
import com.nullnumber1.aifit.core.ui.technique.TechniqueNameLink
import com.nullnumber1.aifit.core.ui.technique.TechniqueSheetHost
import com.nullnumber1.aifit.core.ui.technique.TechniqueSheetTarget
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.history.HistorySwitcherScreen
import com.nullnumber1.aifit.features.history.HistoryView
import com.nullnumber1.aifit.features.history.PlaceLabel
import com.nullnumber1.aifit.features.history.R
import com.nullnumber1.aifit.features.history.WordBreakAwareLayout
import com.nullnumber1.aifit.features.history.list.HistoryListUiState
import com.nullnumber1.aifit.features.history.text
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Standalone F13 progress screen for previews and tests. The app renders this view inside
 * [HistorySwitcherScreen], where the shared top bar keeps the History title and shows no back icon.
 */
@Composable
fun ProgressScreen(
  state: ProgressUiState,
  onBack: () -> Unit,
  onSelectExercise: (String) -> Unit,
  modifier: Modifier = Modifier,
  onRetryLoad: () -> Unit = {},
  techniqueOf: (suspend (String, String) -> TechniqueContent?)? = null,
) {
  HistorySwitcherScreen(
    view = HistoryView.Progress,
    onSelectView = { view -> if (view == HistoryView.Workouts) onBack() },
    listState = HistoryListUiState.Loading,
    progressState = state,
    onOpen = {},
    onSelectExercise = onSelectExercise,
    onRetryLoad = onRetryLoad,
    modifier = modifier,
    techniqueOf = techniqueOf,
  )
}

/** The state-driven content of the Progress view, shared with [HistorySwitcherScreen]. */
@Composable
internal fun ProgressContent(
  state: ProgressUiState,
  onSelectExercise: (String) -> Unit,
  scrollConnection: NestedScrollConnection,
  scrollState: ScrollState,
  onRetryLoad: () -> Unit,
  modifier: Modifier = Modifier,
  techniqueOf: (suspend (String, String) -> TechniqueContent?)? = null,
) {
  ProgressTechniqueHost(
    exerciseNames = (state as? ProgressUiState.Content)?.exerciseNames().orEmpty(),
    techniqueOf = techniqueOf,
  ) { onTechnique ->
    when (state) {
      ProgressUiState.Loading ->
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
      ProgressUiState.Empty ->
        EmptyState(
          title = stringResource(R.string.progress_empty_title),
          body = stringResource(R.string.progress_empty_body),
          modifier = modifier.fillMaxSize(),
        )
      ProgressUiState.Error ->
        ErrorState(
          title = stringResource(R.string.progress_error_title),
          body = stringResource(R.string.progress_error_body),
          onRetry = onRetryLoad,
          modifier = modifier,
        )
      is ProgressUiState.Content ->
        ProgressCharts(
          state,
          onSelectExercise,
          onTechnique,
          scrollConnection,
          scrollState,
          modifier.fillMaxSize(),
        )
    }
  }
}

/**
 * Holds the open technique sheet of the progress screen. Only the exercise id is saved, so after
 * process death the sheet is resolved again from the catalog once the content is back; the name
 * comes from the same chip or metcon the tap belongs to.
 */
@Composable
internal fun ProgressTechniqueHost(
  exerciseNames: Map<String, String>,
  techniqueOf: (suspend (String, String) -> TechniqueContent?)?,
  content: @Composable (onTechnique: (String) -> Unit) -> Unit,
) {
  var openId by rememberSaveable { mutableStateOf<String?>(null) }
  var target by remember { mutableStateOf<TechniqueSheetTarget?>(null) }
  val openName = openId?.let(exerciseNames::get)
  val currentTechniqueOf by rememberUpdatedState(techniqueOf)
  LaunchedEffect(openId, openName) {
    val id = openId
    target =
      if (id == null || openName == null) {
        null
      } else {
        currentTechniqueOf?.invoke(id, openName)?.let { TechniqueSheetTarget(it) }
      }
  }
  content { exerciseId ->
    if (!exerciseNames[exerciseId].isNullOrBlank()) {
      openId = exerciseId
      target = null
    }
  }
  TechniqueSheetHost(
    target = target,
    onDismiss = {
      openId = null
      target = null
    },
  )
}

/** Shown names by exercise id of everything on the screen that opens a technique. */
private fun ProgressUiState.Content.exerciseNames(): Map<String, String> =
  metcons.flatMap { it.exercises }.associate { it.exerciseId to it.name } +
    exercises.associate { it.exerciseId to it.name }

@Composable
private fun ProgressCharts(
  state: ProgressUiState.Content,
  onSelectExercise: (String) -> Unit,
  onTechnique: (String) -> Unit,
  scrollConnection: NestedScrollConnection,
  scrollState: ScrollState,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier =
      modifier
        .nestedScroll(scrollConnection)
        .verticalScroll(scrollState)
        .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.s),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xl),
  ) {
    AttendanceIsland(state.attendance, state.attendanceByPlace, Modifier.entrance(0))
    // Running shares the first stagger with attendance: both are overview charts, and keeping the
    // later indices fixed preserves the entrance timing of the lift and metcon islands.
    if (state.running != null) RunningIsland(state.running, Modifier.entrance(0))
    StrengthIsland(
      state.exercises,
      state.selectedExerciseId,
      onSelectExercise,
      onTechnique,
      Modifier.entrance(1),
    )
    MetconsIsland(state.metcons, onTechnique, Modifier.entrance(2))
  }
}

/** Running distance bars and pace line; the host omits the island when there are no runs. */
@Composable
private fun RunningIsland(state: RunningProgressUi, modifier: Modifier = Modifier) {
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
    SectionHeader(title = stringResource(R.string.progress_running))
    // Repeated runs can be older than this window; an all-zero chart would add no information.
    if (state.distanceByWeek.any { it.value > 0f }) {
      IslandChart {
        Column(
          modifier = Modifier.padding(AppTheme.spacing.l),
          verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
        ) {
          Text(
            text = stringResource(R.string.progress_running_distance),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
          )
          val kmUnit = stringResource(R.string.progress_running_km)
          val pattern = stringResource(CoreR.string.value_with_unit)
          val locale = LocalConfiguration.current.locales[0]
          val label: (Float) -> String = { distanceLabel(it, kmUnit, locale, pattern) }
          WeeklyBarChart(
            bars = state.distanceByWeek,
            contentDescription =
              spokenSummary(
                stringResource(R.string.progress_running_distance),
                state.distanceByWeek,
                label,
              ),
            valueLabel = label,
            minBarHeight = with(LocalDensity.current) { AppTheme.sizes.chartBarMin.toPx() },
            captionValue = { it },
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }
    }
    if (state.pace.isNotEmpty()) {
      IslandChart {
        Column(
          modifier = Modifier.padding(AppTheme.spacing.l),
          verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
        ) {
          Text(
            text = stringResource(R.string.progress_running_pace),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
          )
          val minutesUnit = stringResource(CoreR.string.dose_unit_minutes)
          val secondsUnit = stringResource(CoreR.string.dose_unit_seconds)
          val perKmUnit = stringResource(R.string.progress_running_per_km)
          val label: (Float) -> String = {
            state.paceLabel(it, minutesUnit, secondsUnit, perKmUnit)
          }
          LineChart(
            points = state.pace,
            contentDescription =
              spokenSummary(stringResource(R.string.progress_running_pace), state.pace, label),
            valueLabel = label,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }
    }
    if (state.repeated.isNotEmpty()) {
      RepeatedRunsIsland(state.repeated)
    }
  }
}

/** One card per repeated run, newest first; finish time falls as the runner improves. */
@Composable
private fun RepeatedRunsIsland(runs: List<RepeatedRunUi>, modifier: Modifier = Modifier) {
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
    SectionHeader(title = stringResource(R.string.progress_repeated_runs), count = runs.size)
    IslandGroup(title = null) {
      runs.forEach { run -> row(run.key) { RepeatedRunCard(run) } }
    }
  }
}

@Composable
private fun RepeatedRunCard(run: RepeatedRunUi) {
  val place = run.place.text()
  val locale = LocalConfiguration.current.locales[0]
  val distance = distanceLabel(run.distanceKm, stringResource(R.string.progress_running_km), locale)
  // Only the drawn title joins the number and the unit; the spoken description keeps a plain space.
  val titleDistance =
    titleDistanceLabel(run.distanceKm, stringResource(R.string.progress_running_km), locale)
  Column(
    modifier = Modifier.padding(AppTheme.spacing.l),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
  ) {
    val title = stringResource(R.string.progress_repeated_run_title, place, titleDistance)
    Text(
      // Display only: the zero-width space is a break opportunity after a hyphen already in the
      // name. Automatic hyphenation is forbidden because it inserts hyphens into ordinary words and
      // renders differently on the device than in the layout used by tests.
      text = title.breakableAfterHyphens(),
      style =
        MaterialTheme.typography.titleMedium.copy(
          lineBreak = LineBreak.Paragraph,
          hyphens = Hyphens.None,
        ),
      modifier = Modifier.semantics { heading() },
    )
    Text(
      text = stringResource(R.string.progress_repeated_run_hint),
      style = MaterialTheme.typography.bodyMedium,
    )
    val pattern = stringResource(CoreR.string.value_with_unit)
    val hoursUnit = stringResource(CoreR.string.dose_unit_hours)
    val minutesUnit = stringResource(CoreR.string.dose_unit_minutes)
    val secondsUnit = stringResource(CoreR.string.dose_unit_seconds)
    val timeLabel: (Float) -> String = {
      runTimeLabel(it.toInt().coerceAtLeast(0), hoursUnit, minutesUnit, secondsUnit, pattern)
    }
    LineChart(
      points = run.points,
      contentDescription =
        spokenSummary(
          stringResource(R.string.progress_repeated_run_results, place, distance),
          run.points,
          timeLabel,
        ),
      valueLabel = timeLabel,
      modifier = Modifier.fillMaxWidth(),
    )
    // FlowRow measures each tile at its natural width: two short tiles share a row, and only
    // overflowing pairs wrap. A fixed weight would make both fill the row and always stack.
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
      verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
    ) {
      listOf(
          stringResource(R.string.progress_repeated_run_latest) to run.latestSec,
          stringResource(R.string.progress_repeated_run_best) to run.bestSec,
        )
        .forEach { (caption, seconds) ->
          Column(
            modifier = Modifier.widthIn(min = AppTheme.sizes.statTileMin),
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xxs),
          ) {
            Text(text = caption, style = MaterialTheme.typography.labelMedium)
            StatTile(runTimePart(seconds), inlineUnit = true)
          }
        }
    }
  }
}

@Composable
private fun AttendanceIsland(
  points: List<ChartPoint>,
  byPlace: List<AttendanceWeekUi>,
  modifier: Modifier = Modifier,
) {
  val weeks = attendanceWindow(points)
  // A bar holds the number of workouts in its week, so the caption counts workouts, not minutes.
  val resources = LocalResources.current
  val workoutsLabel: (Float) -> String = {
    val count = it.roundToInt()
    resources.getQuantityString(R.plurals.progress_attendance_workouts, count, count)
  }
  val totalWorkouts = weeks.sumOf { it.value.toDouble() }.roundToInt()
  val activeWeeks = weeks.count { it.value > 0f }
  val stacks =
    placeStacks(weeks, byPlace, attendancePalette(), MaterialTheme.colorScheme.primaryContainer)
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
    SectionHeader(title = stringResource(R.string.progress_attendance))
    StatTileRow(
      listOf(
        DosePart(
          totalWorkouts.toString(),
          pluralStringResource(R.plurals.progress_stat_workouts, totalWorkouts),
        ),
        DosePart(
          activeWeeks.toString(),
          pluralStringResource(R.plurals.progress_stat_active_weeks, activeWeeks),
        ),
      ),
    )
    IslandChart {
      // Same inner padding as the lift and metcon charts: the top caption clears the rounded edge.
      Box(Modifier.padding(AppTheme.spacing.l)) {
        WeeklyBarChart(
          bars = weeks,
          valueLabel = workoutsLabel,
          segmentsByBar = stacks.segments,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }
    if (stacks.places.isNotEmpty()) {
      // Compact legend: a swatch and a place name per stack, never a glued separator string.
      Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
        Text(
          text = stringResource(R.string.history_place),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
          verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
        ) {
          stacks.places.forEach { place ->
            val placeName = place.text().breakableAfterHyphens()
            val swatch: @Composable () -> Unit = {
              Box(
                Modifier.size(AppTheme.sizes.legendSwatch)
                  .clip(MaterialTheme.shapes.extraSmall)
                  .background(stacks.colorByPlace.getValue(place)),
              )
            }
            WordBreakAwareLayout(
              inline = { onTextLayout ->
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
                ) {
                  swatch()
                  Text(
                    text = placeName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    onTextLayout = onTextLayout,
                  )
                }
              },
              stacked = {
                Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
                  swatch()
                  Text(
                    text = placeName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                }
              },
              inputs = arrayOf(placeName),
            )
          }
        }
      }
    }
  }
}

/** Theme-only swatches for named places; `primaryContainer` stays reserved for no place. */
@Composable
private fun attendancePalette(): List<Color> =
  with(MaterialTheme.colorScheme) {
    listOf(primary, secondary, tertiary, secondaryContainer, tertiaryContainer)
  }

/** Legend entries, their colors and the bar segments, all from one rule. */
internal data class PlaceStacks(
  val places: List<PlaceLabel>,
  val colorByPlace: Map<PlaceLabel, Color>,
  val segments: List<List<ChartSegment>>,
)

/**
 * Stacks and legend exist only when the visible weeks contain at least two distinct named places.
 * Below that threshold no segments are passed, so the chart keeps its plain bars. A no-place part
 * is drawn in [noPlaceColor] but never becomes a legend entry.
 */
internal fun placeStacks(
  weeks: List<ChartPoint>,
  byPlace: List<AttendanceWeekUi>,
  palette: List<Color>,
  noPlaceColor: Color,
): PlaceStacks {
  val countsByLabel = byPlace.associateBy { it.label }
  val visible = weeks.mapNotNull { countsByLabel[it.label] }
  val places = visible.flatMap { it.byPlace }.map { it.place }.distinct().sortedBy { it.key }
  if (places.size < 2) {
    return PlaceStacks(emptyList(), emptyMap(), List(weeks.size) { emptyList() })
  }
  val colorByPlace =
    places.mapIndexed { index, place -> place to palette[index % palette.size] }.toMap()
  val segments = weeks.map { week ->
    val counts = countsByLabel[week.label]
    buildList {
      counts
        ?.byPlace
        .orEmpty()
        .filter { it.count > 0f }
        .sortedBy { it.key }
        .forEach { add(ChartSegment(it.count, colorByPlace.getValue(it.place))) }
      val none = counts?.noPlace ?: 0
      if (none > 0) add(ChartSegment(none.toFloat(), noPlaceColor))
    }
  }
  return PlaceStacks(places, colorByPlace, segments)
}

@Composable
private fun StrengthIsland(
  exercises: List<ExerciseProgressUi>,
  selectedId: String?,
  onSelectExercise: (String) -> Unit,
  onTechnique: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
    SectionHeader(
      title = stringResource(R.string.progress_strength),
      count = exercises.size.takeIf { it > 0 },
    )
    if (exercises.isEmpty()) {
      ProgressEmptyHint(stringResource(R.string.progress_strength_hint), BlockKind.Strength)
    } else {
      Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        exercises.forEach { exercise ->
          val selected = exercise.exerciseId == selectedId
          FilterChip(
            selected = selected,
            onClick = { onSelectExercise(exercise.exerciseId) },
            label = { LiftChipLabel(exercise.name) },
            // Single choice: primary fill with an onPrimary check, as required by DESIGN.md.
            leadingIcon =
              if (selected) {
                { Icon(Icons.Filled.Check, contentDescription = null) }
              } else null,
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primary,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
              ),
            border =
              FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = selected,
                borderColor = MaterialTheme.colorScheme.outlineVariant,
                selectedBorderColor = MaterialTheme.colorScheme.primary,
                borderWidth = AppTheme.spacing.xxs,
                selectedBorderWidth = AppTheme.spacing.xxs,
              ),
            modifier = Modifier.heightIn(min = AppTheme.sizes.touchTarget),
          )
          // A separate sibling: the chip keeps its tap for the chart filter.
          TechniqueInfoButton(
            exerciseName = exercise.name,
            onClick = { onTechnique(exercise.exerciseId) },
          )
        }
      }
      val selected = exercises.firstOrNull { it.exerciseId == selectedId }
      if (selected != null) {
        IslandChart {
          LiftChart(
            title = stringResource(R.string.progress_top_set),
            points = selected.topKg,
            description = stringResource(R.string.progress_top_description, selected.name),
            hint =
              stringResource(R.string.progress_trend_hint).takeIf {
                selected.topKg.size < COUNT_FOR_TREND
              },
            trend = selected.trend,
          )
        }
        IslandChart {
          LiftChart(
            title = stringResource(R.string.progress_volume),
            points = selected.volumeKg,
            description = stringResource(R.string.progress_volume_description, selected.name),
            hint = null,
            trend = null,
          )
        }
      } else {
        ProgressEmptyHint(stringResource(R.string.progress_select_lift), BlockKind.Strength)
      }
    }
  }
}

/**
 * A lift chip label stays on one line; a name longer than the chip fades at its edge instead of
 * being clipped mid-glyph (DESIGN.md: truncation is `fadeOverflow`, not an ellipsis). The full name
 * stays in the chip's text semantics and in the technique button's spoken label.
 */
@Composable
private fun LiftChipLabel(text: String) {
  var overflowing by remember { mutableStateOf(false) }
  Text(
    text = text,
    maxLines = 1,
    softWrap = false,
    overflow = TextOverflow.Clip,
    onTextLayout = { overflowing = it.hasVisualOverflow },
    modifier =
      if (overflowing) Modifier.fadeOverflow(true, FadeOverflowOrientation.End) else Modifier,
  )
}

@Composable
private fun LiftChart(
  title: String,
  points: List<ChartPoint>,
  description: String,
  hint: String?,
  trend: Trend?,
) {
  Column(
    modifier = Modifier.padding(AppTheme.spacing.l),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
  ) {
    // The hint drops below the title instead of squeezing it at double font, as in DESIGN.md.
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
      verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
      itemVerticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.semantics { heading() },
      )
      if (hint != null) {
        Text(hint, style = MaterialTheme.typography.bodyMedium)
      } else if (trend != null) {
        TrendBadge(trend)
      }
    }
    val kgUnit = stringResource(CoreR.string.dose_unit_kg)
    val pattern = stringResource(CoreR.string.value_with_unit)
    val locale = LocalConfiguration.current.locales[0]
    val kgLabel: (Float) -> String = {
      formatValueWithUnit(pattern, formatNumber(it.toString().toDouble(), locale), kgUnit)
    }
    LineChart(
      points = points,
      contentDescription = spokenSummary(description, points, kgLabel),
      valueLabel = kgLabel,
      modifier = Modifier.fillMaxWidth(),
    )
  }
}

@Composable
private fun TrendBadge(trend: Trend) {
  val (label, icon, tone) =
    when (trend) {
      Trend.Up ->
        Triple(R.string.progress_trend_up, Icons.Filled.KeyboardArrowUp, BadgeTone.Primary)
      Trend.Flat ->
        Triple(
          R.string.progress_trend_flat,
          Icons.AutoMirrored.Filled.KeyboardArrowRight,
          BadgeTone.Secondary,
        )
      Trend.Down ->
        Triple(R.string.progress_trend_down, Icons.Filled.KeyboardArrowDown, BadgeTone.Tertiary)
    }
  StatusBadge(label = stringResource(label), tone = tone, icon = icon, wrapLabel = true)
}

@Composable
private fun MetconsIsland(
  metcons: List<MetconProgressUi>,
  onTechnique: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
    SectionHeader(
      title = stringResource(R.string.progress_metcons),
      count = metcons.size.takeIf { it > 0 },
    )
    if (metcons.isEmpty()) {
      ProgressEmptyHint(stringResource(R.string.progress_metcons_hint), BlockKind.Metcon)
    } else {
      IslandGroup(title = null) {
        metcons.forEach { metcon -> row(metcon.key) { MetconChart(metcon, onTechnique) } }
      }
    }
  }
}

@Composable
private fun MetconChart(metcon: MetconProgressUi, onTechnique: (String) -> Unit) {
  Column(
    modifier = Modifier.padding(AppTheme.spacing.l),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
  ) {
    StatusBadge(label = metcon.formatLabel, tone = BadgeTone.Neutral)
    // Every name is its own full-width target, so a metcon opens each of its exercises. The gap
    // keeps two neighbouring targets apart.
    Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xxs)) {
      metcon.exercises.forEach { exercise ->
        TechniqueNameLink(
          exerciseName = exercise.name,
          onClick = { onTechnique(exercise.exerciseId) },
          style = MaterialTheme.typography.titleMedium,
          modifier = Modifier.fillMaxWidth().semantics { heading() },
        )
      }
    }
    val minutesUnit = stringResource(CoreR.string.dose_unit_minutes)
    val secondsUnit = stringResource(CoreR.string.dose_unit_seconds)
    val roundsWords =
      UnitWords(
        pluralStringResource(CoreR.plurals.dose_unit_rounds, 1),
        pluralStringResource(CoreR.plurals.dose_unit_rounds, 2),
      )
    val repsWords =
      UnitWords(
        pluralStringResource(CoreR.plurals.dose_unit_reps, 1),
        pluralStringResource(CoreR.plurals.dose_unit_reps, 2),
      )
    val pattern = stringResource(CoreR.string.value_with_unit)
    val valueLabel: (Float) -> String = {
      metcon.unit.formatValue(it, minutesUnit, secondsUnit, roundsWords, repsWords, pattern)
    }
    LineChart(
      points = metcon.points,
      contentDescription =
        spokenSummary(
          stringResource(
            R.string.progress_metcon_description,
            metcon.exercises.joinToString(", ") { it.name },
          ),
          metcon.points,
          valueLabel,
        ),
      valueLabel = valueLabel,
      modifier = Modifier.fillMaxWidth(),
    )
  }
}

/**
 * Anchored hint for a section without data: an island that starts at the same edge as the section
 * title and the other islands, a block-kind `ShapedIcon`, and caption text at the row inset. A bare
 * inset text line has no anchor and reads as a layout accident (DESIGN.md, "Anchors and
 * structure").
 */
@Composable
private fun ProgressEmptyHint(text: String, kind: BlockKind) {
  IslandGroup(title = null) {
    row {
      IslandRow(
        headline = text,
        headlineStyle = MaterialTheme.typography.bodyMedium,
        leadingContent = { BlockKindIcon(kind, modifier = Modifier.islandRowAnchor()) },
      )
    }
  }
}

/** Chart title followed by its lowest, highest and latest value, as `LineChart` asks. */
@Composable
private fun spokenSummary(
  title: String,
  points: List<ChartPoint>,
  label: (Float) -> String,
): String {
  val summary = chartSummary(points, label) ?: return title
  return stringResource(R.string.progress_chart_summary, title, summary[0], summary[1], summary[2])
}

/** One segmented island row around a chart; charts never sit on a flat screen background. */
@Composable
private fun IslandChart(content: @Composable () -> Unit) {
  IslandGroup(title = null) { row { content() } }
}

private const val COUNT_FOR_TREND = 2

private fun series(vararg entries: Pair<String, Float>): List<ChartPoint> =
  entries.map { (label, value) ->
    ChartPoint(label, value)
  }

private val sampleAttendanceValues = listOf(2f, 3f, 0f, 4f, 3f, 5f, 2f, 4f, 3f, 5f, 4f, 3f)

/** Synthetic full data for previews, screenshots and semantics tests. */
internal val sampleProgress =
  ProgressUiState.Content(
    attendance =
      sampleAttendanceValues.mapIndexed { index, value -> ChartPoint("${index + 1}", value) },
    attendanceByPlace =
      sampleAttendanceValues.mapIndexed { index, value ->
        val gym = (value / 2f).toInt().toFloat()
        val outdoors = PlaceLabel.Named("Outdoors")
        AttendanceWeekUi(
          "${index + 1}",
          listOf(
            AttendancePlaceCountUi(PlaceLabel.DefaultPlace, PlaceLabel.DefaultPlace.key, gym),
            AttendancePlaceCountUi(outdoors, outdoors.key, value - gym),
          ),
        )
      },
    exercises =
      listOf(
        ExerciseProgressUi(
          "back-squat",
          "Back squat",
          series("Sep" to 80f, "Oct" to 82.5f, "Nov" to 85f, "Dec" to 87.5f),
          series("Sep" to 3200f, "Oct" to 3500f, "Nov" to 3900f, "Dec" to 4200f),
          Trend.Up,
        ),
        ExerciseProgressUi(
          "bench-press",
          "Bench press",
          series("Oct" to 60f, "Dec" to 60f),
          series("Oct" to 1800f, "Dec" to 1800f),
          Trend.Flat,
        ),
      ),
    selectedExerciseId = "back-squat",
    metcons =
      listOf(
        MetconProgressUi(
          "cindy",
          "AMRAP",
          listOf(MetconExerciseUi("burpee", "Burpee"), MetconExerciseUi("row", "Row")),
          MetconUnit.RoundsAndReps,
          series("Sep" to 4.08f, "Oct" to 5.12f, "Dec" to 5.15f),
        ),
        MetconProgressUi(
          "grace",
          "For time",
          listOf(MetconExerciseUi("thruster", "Thruster")),
          MetconUnit.Seconds,
          series("Sep" to 255f, "Nov" to 225f, "Dec" to 198f),
        ),
      ),
  )

/** Synthetic runs for previews, screenshot tests and semantics tests (F13). */
internal val runningProgress =
  sampleProgress.copy(
    running =
      RunningProgressUi(
        distanceByWeek =
          listOf(0f, 0f, 0f, 0f, 0f, 6f, 8f, 0f, 12f, 0f, 10f, 12f).mapIndexed { index, km ->
            ChartPoint("${index + 1}", km)
          },
        pace =
          listOf(
            ChartPoint("Sep", 330f),
            ChartPoint("Oct", 315f),
            ChartPoint("Nov", 306f),
            ChartPoint("Dec", 300f),
          ),
      ),
  )

/**
 * Several weeks of runs with one week holding a single 0.4 km run. Synthetic data for the pace
 * chart references at both text languages and at double font scale.
 */
internal val paceWithShortRun =
  sampleProgress.copy(
    running =
      RunningProgressUi(
        distanceByWeek =
          run {
            val formatter = AppDateFormatter(Locale.ENGLISH)
            val first = LocalDate.of(2026, 9, 14)
            listOf(0f, 5.2f, 8f, 0f, 10.4f, 6.3f, 9.1f, 0f, 12.4f, 7.5f, 11.2f, 0.4f).mapIndexed {
              index,
              km ->
              val week = first.plusWeeks(index.toLong())
              ChartPoint(formatter.short(week), km, formatter.month(week))
            }
          },
        pace =
          listOf(
            ChartPoint("Sep 21", 335f),
            ChartPoint("Sep 28", 321f),
            ChartPoint("Oct 12", 342f),
            ChartPoint("Oct 19", 329f),
            ChartPoint("Oct 26", 313f),
            ChartPoint("Nov 9", 306f),
            ChartPoint("Nov 16", 331f),
            ChartPoint("Nov 23", 298f),
            ChartPoint("Nov 30", 320f),
          ),
      ),
  )

/** Synthetic repeated runs for previews, screenshots and semantics tests (F13). */
internal val repeatedRunsProgress =
  runningProgress.copy(
    running =
      runningProgress.running!!.copy(
        repeated =
          listOf(
            RepeatedRunUi(
              key = "park-5",
              place = PlaceLabel.Named("Riverside Park"),
              distanceKm = 5f,
              points = series("Nov" to 1_570f, "Dec" to 1_660f),
              latestSec = 1_660,
              bestSec = 1_570,
            ),
            RepeatedRunUi(
              key = "track-4.5",
              place = PlaceLabel.Named("Outdoor track"),
              distanceKm = 4.5f,
              points = series("Oct" to 2_010f, "Nov" to 1_950f),
              latestSec = 1_950,
              bestSec = 1_950,
            ),
          ),
      ),
  )

/**
 * One lift logged once and no metcons: the trend hint and the empty-metcons caption are visible.
 */
internal val sparseProgress =
  ProgressUiState.Content(
    attendance = listOf(ChartPoint("12", 1f)),
    attendanceByPlace =
      listOf(
        AttendanceWeekUi(
          "12",
          listOf(AttendancePlaceCountUi(PlaceLabel.DefaultPlace, PlaceLabel.DefaultPlace.key, 1f)),
        ),
      ),
    exercises =
      listOf(
        ExerciseProgressUi(
          "deadlift",
          "Deadlift",
          series("Dec" to 100f),
          series("Dec" to 600f),
          null,
        ),
      ),
    selectedExerciseId = "deadlift",
    metcons = emptyList(),
  )

/** Finished workouts with no weighted sets: the Strength section explains its empty state. */
internal val strengthEmptyProgress =
  sampleProgress.copy(exercises = emptyList(), selectedExerciseId = null)

/** One place in every week: the chart keeps its original bars and shows no legend. */
internal val singlePlaceProgress =
  sampleProgress.copy(
    attendanceByPlace =
      sampleAttendanceValues.mapIndexed { index, value ->
        AttendanceWeekUi(
          "${index + 1}",
          listOf(
            AttendancePlaceCountUi(PlaceLabel.DefaultPlace, PlaceLabel.DefaultPlace.key, value),
          ),
        )
      },
  )

/** Two places in different weeks: the legend and the bar colors must still agree. */
internal val separatePlacesProgress =
  sampleProgress.copy(
    attendanceByPlace =
      sampleAttendanceValues.mapIndexed { index, value ->
        val place = if (index % 2 == 0) PlaceLabel.DefaultPlace else PlaceLabel.Named("Outdoors")
        AttendanceWeekUi(
          "${index + 1}",
          if (value > 0f) listOf(AttendancePlaceCountUi(place, place.key, value)) else emptyList(),
        )
      },
  )

/** Only workouts without a place: the bars stay plain and no legend is shown. */
internal val noPlaceProgress =
  sampleProgress.copy(
    attendanceByPlace =
      sampleAttendanceValues.mapIndexed { index, value ->
        AttendanceWeekUi("${index + 1}", emptyList(), value.toInt())
      },
  )

/** Two named places together with no-place workouts: only the names get legend entries. */
internal val twoPlacesAndNoPlaceProgress =
  sampleProgress.copy(
    attendanceByPlace =
      sampleAttendanceValues.mapIndexed { index, value ->
        val none = if (value > 1f) 1 else 0
        val named = ((value - none) / 2f).toInt().toFloat()
        val outdoors = PlaceLabel.Named("Outdoors")
        AttendanceWeekUi(
          "${index + 1}",
          listOf(
            AttendancePlaceCountUi(PlaceLabel.DefaultPlace, PlaceLabel.DefaultPlace.key, named),
            AttendancePlaceCountUi(outdoors, outdoors.key, value - none - named),
          ),
          noPlace = none,
        )
      },
  )

@Preview(name = "Progress, full, light")
@Composable
private fun ProgressFullLightPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Light)) { ProgressScreen(sampleProgress, {}, {}) }
}

@Preview(name = "Progress, full, dark")
@Composable
private fun ProgressFullDarkPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Dark)) { ProgressScreen(sampleProgress, {}, {}) }
}

@Preview(name = "Progress, running, light")
@Composable
private fun ProgressRunningLightPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Light)) { ProgressScreen(runningProgress, {}, {}) }
}

@Preview(name = "Progress, running, dark")
@Composable
private fun ProgressRunningDarkPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Dark)) { ProgressScreen(runningProgress, {}, {}) }
}

@Preview(name = "Progress, repeated runs, light")
@Composable
private fun ProgressRepeatedLightPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Light)) { ProgressScreen(repeatedRunsProgress, {}, {}) }
}

@Preview(name = "Progress, repeated runs, dark")
@Composable
private fun ProgressRepeatedDarkPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Dark)) { ProgressScreen(repeatedRunsProgress, {}, {}) }
}

@Preview(name = "Progress, read error")
@Composable
private fun ProgressErrorPreview() {
  AppTheme { ProgressScreen(ProgressUiState.Error, {}, {}) }
}
