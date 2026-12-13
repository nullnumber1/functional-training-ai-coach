package com.nullnumber1.aifit.features.workout.log

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import com.nullnumber1.aifit.core.ui.R as UiR
import com.nullnumber1.aifit.core.ui.component.RollingText
import com.nullnumber1.aifit.core.ui.component.island.segmentedShape
import com.nullnumber1.aifit.core.ui.label.DosePart
import com.nullnumber1.aifit.core.ui.label.DoseSegment
import com.nullnumber1.aifit.core.ui.label.formatNumber
import com.nullnumber1.aifit.core.ui.label.pacePart
import com.nullnumber1.aifit.core.ui.label.runTimePart
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R

private const val INDEX_WEIGHT = 1f
private const val DOSE_WEIGHT = 2.5f
private const val CHECK_WEIGHT = 0.5f

/** A number and its unit are one unbreakable group (DESIGN.md, "Data and numbers"). */
private const val NBSP = '\u00A0'

/** Tag of a logged run line, so a UI test can long press the round it needs. */
internal const val RUN_LOG_ROW_TAG = "run_log_row"

/**
 * Dense, card-free log table (F8). Planned sets can be tapped and long pressed; plan-only rows of a
 * timed block are informational because its result is entered once, through the block result.
 */
@Composable
fun SetLogTable(
  rows: List<SetRowUi>,
  onTap: (SetRowUi) -> Unit,
  onLongPress: (SetRowUi) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier.semantics { collectionInfo = CollectionInfo(rows.size, 1) }) {
    Row(
      Modifier.fillMaxWidth()
        .padding(horizontal = AppTheme.spacing.m, vertical = AppTheme.spacing.xs),
      horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      // "Run" describes the whole table, not just its first line: a jump or a carry beside a run
      // leaves the neutral heading in both languages.
      val firstColumn =
        if (rows.isNotEmpty() && rows.all { it.isRun }) R.string.log_column_round
        else R.string.log_column_set
      TableHeading(stringResource(firstColumn), INDEX_WEIGHT, "set_log_head_0")
      TableHeading(stringResource(R.string.log_column_plan), DOSE_WEIGHT, "set_log_head_1")
      TableHeading(stringResource(R.string.log_column_fact), DOSE_WEIGHT, "set_log_head_2")
      // A glyph stays legible at fontScale 2; the word "Done" split into single letters.
      Box(
        Modifier.weight(CHECK_WEIGHT).testTag("set_log_head_3"),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          Icons.Default.Check,
          contentDescription = stringResource(R.string.log_column_done),
          tint = LocalContentColor.current,
        )
      }
    }
    HorizontalDivider()
    groupRows(rows).forEachIndexed { groupIndex, group ->
      if (groupIndex > 0) Spacer(Modifier.height(AppTheme.spacing.m))
      Text(
        group.rows.first().exerciseName,
        style = MaterialTheme.typography.titleSmall,
        color = LocalContentColor.current,
        modifier =
          Modifier.padding(horizontal = AppTheme.spacing.m, vertical = AppTheme.spacing.xs),
      )
      // Rows of one exercise are one segmented island: only the outer corners are large.
      Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xxs)) {
        group.rows.forEachIndexed { indexInGroup, row ->
          val index = group.startIndex + indexInGroup
          if (row.isRun) {
            RunTableRow(row, index, indexInGroup, group.rows.size, onTap, onLongPress)
          } else {
            SetTableRow(row, index, indexInGroup, group.rows.size, onTap, onLongPress)
          }
        }
      }
    }
  }
}

/** Consecutive rows of one exercise, counted as a segmented group (including run rows). */
private data class SetRowGroup(val startIndex: Int, val rows: List<SetRowUi>)

private fun groupRows(rows: List<SetRowUi>): List<SetRowGroup> = buildList {
  var start = 0
  rows.forEachIndexed { index, row ->
    if (index > 0 && row.itemIndex != rows[index - 1].itemIndex) {
      add(SetRowGroup(start, rows.subList(start, index)))
      start = index
    }
  }
  if (rows.isNotEmpty()) add(SetRowGroup(start, rows.subList(start, rows.size)))
}

@Composable
private fun RowScope.TableHeading(text: String, weight: Float, tag: String) {
  Text(
    text,
    style = MaterialTheme.typography.labelMedium,
    color = LocalContentColor.current,
    modifier = Modifier.weight(weight).testTag(tag),
  )
}

@Composable
private fun SetTableRow(
  row: SetRowUi,
  index: Int,
  groupIndex: Int,
  groupCount: Int,
  onTap: (SetRowUi) -> Unit,
  onLongPress: (SetRowUi) -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val background = if (row.done) colors.secondaryContainer else colors.surface
  val content = if (row.done) colors.onSecondaryContainer else colors.onSurface
  val tapLabel = stringResource(R.string.log_log_set)
  val editLabel = stringResource(R.string.log_edit_set)
  val interaction =
    if (row.interactive) {
      Modifier.combinedClickable(
        onClick = { onTap(row) },
        onClickLabel = tapLabel,
        onLongClick = { onLongPress(row) },
        onLongClickLabel = editLabel,
      )
    } else Modifier
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(segmentedShape(groupIndex, groupCount))
        .background(background)
        .heightIn(min = AppTheme.sizes.touchTarget)
        .then(interaction)
        .semantics { collectionItemInfo = CollectionItemInfo(index, 1, 0, 1) }
        .padding(horizontal = AppTheme.spacing.m, vertical = AppTheme.spacing.xs),
    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      (row.setIndex + 1).toString(),
      style = AppTheme.numerals.metric,
      color = if (row.done) content else colors.primary,
      modifier = Modifier.weight(INDEX_WEIGHT).testTag("set_log_cell_0"),
    )
    DoseCell(plannedDose(row), logged = false, "set_log_cell_1")
    DoseCell(row.loggedKg, row.loggedReps, logged = true, "set_log_cell_2")
    Box(Modifier.weight(CHECK_WEIGHT).testTag("set_log_cell_3"), Alignment.Center) {
      if (row.done) {
        Icon(
          Icons.Default.Check,
          contentDescription = stringResource(R.string.log_set_done),
          tint = content,
        )
      }
    }
  }
}

/** One run round: tap logs the prescription, long press opens the distance and time editor. */
@Composable
private fun RunTableRow(
  row: SetRowUi,
  index: Int,
  groupIndex: Int,
  groupCount: Int,
  onTap: (SetRowUi) -> Unit,
  onLongPress: (SetRowUi) -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val background = if (row.done) colors.secondaryContainer else colors.surface
  val content = if (row.done) colors.onSecondaryContainer else colors.onSurface
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(segmentedShape(groupIndex, groupCount))
        .background(background)
        .heightIn(min = AppTheme.sizes.touchTarget)
        .testTag(RUN_LOG_ROW_TAG)
        .combinedClickable(
          onClick = { onTap(row) },
          onClickLabel = stringResource(R.string.log_log_run),
          onLongClick = { onLongPress(row) },
          onLongClickLabel = stringResource(R.string.log_edit_run),
        )
        .semantics { collectionItemInfo = CollectionItemInfo(index, 1, 0, 1) }
        .padding(horizontal = AppTheme.spacing.m, vertical = AppTheme.spacing.xs),
    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      (row.setIndex + 1).toString(),
      style = AppTheme.numerals.metric,
      color = if (row.done) content else colors.primary,
      modifier = Modifier.weight(INDEX_WEIGHT).testTag("set_log_cell_0"),
    )
    DoseCell(
      runParts(row.plannedDistanceM, row.plannedTimeSec, paceSecondsPerKm = null) +
        caloriesPart(row.plannedCalories),
      logged = false,
      tag = "set_log_cell_1",
    )
    DoseCell(
      runParts(row.loggedDistanceM, row.loggedTimeSec, row.loggedPace),
      logged = true,
      tag = "set_log_cell_2",
    )
    Box(Modifier.weight(CHECK_WEIGHT).testTag("set_log_cell_3"), Alignment.Center) {
      if (row.done) {
        Icon(
          Icons.Default.Check,
          contentDescription = stringResource(R.string.log_set_done),
          tint = content,
        )
      }
    }
  }
}

/** Run distances read in km for whole kilometres and in m otherwise; pace has its own chip. */
@Composable
private fun runParts(distanceM: Double?, timeSec: Int?, paceSecondsPerKm: Long?): List<DosePart> {
  val km = stringResource(R.string.log_unit_km)
  val metres = stringResource(R.string.log_unit_m)
  val paceUnit = stringResource(R.string.log_pace_unit)
  val locale = LocalConfiguration.current.locales[0]
  val distance = distanceM?.let { value ->
    if (value >= RunLogState.METERS_PER_KM && value % RunLogState.METERS_PER_KM == 0.0) {
      DosePart(formatNumber(value / RunLogState.METERS_PER_KM, locale), km)
    } else {
      DosePart(formatNumber(value, locale), metres)
    }
  }
  val time = timeSec?.takeIf { it > 0 }?.let { runTimePart(it) }
  return listOfNotNull(
    distance,
    time,
    paceSecondsPerKm?.let { pacePart(it, paceUnit) },
  )
}

/**
 * Plan is a neutral chip, the logged fact a bold primary one. The log's plural for reps is shorter
 * than the generic dose word, so a large-font value stays inside its column without a mid-word
 * break.
 */
@Composable
private fun RowScope.DoseCell(kg: Double?, reps: Int?, logged: Boolean, tag: String) =
  DoseCell(weightAndReps(kg, reps), logged, tag)

@Composable
private fun weightAndReps(kg: Double?, reps: Int?): List<DosePart> {
  val locale = LocalConfiguration.current.locales[0]
  return listOfNotNull(
    kg?.let { DosePart(formatNumber(it, locale), stringResource(R.string.log_kg)) },
    reps?.let { DosePart(it.toString(), pluralStringResource(R.plurals.log_unit_reps, it)) },
  )
}

/** Calories use the shared dose unit, so the chip reads the same as in the plan (F8). */
@Composable
private fun caloriesPart(calories: Int?): List<DosePart> =
  calories?.let {
    listOf(DosePart(it.toString(), pluralStringResource(UiR.plurals.dose_unit_calories, it)))
  } ?: emptyList()

/** A non-run row keeps its prescribed distance or time, so a carry still shows its dose. */
@Composable
private fun plannedDose(row: SetRowUi): List<DosePart> =
  weightAndReps(row.plannedKg, row.plannedReps) +
    runParts(row.plannedDistanceM, row.plannedTimeSec, paceSecondsPerKm = null) +
    caloriesPart(row.plannedCalories)

@Composable
private fun RowScope.DoseCell(parts: List<DosePart>, logged: Boolean, tag: String) {
  if (parts.isEmpty()) {
    Text(
      stringResource(R.string.log_unknown),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.weight(DOSE_WEIGHT).testTag(tag),
    )
    return
  }
  FlowRow(
    modifier = Modifier.weight(DOSE_WEIGHT).testTag(tag),
    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xxs),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xxs),
  ) {
    parts.forEach { TableDoseChip(it, logged) }
  }
}

/**
 * One dose chip: a number and its unit are joined by a non-breaking space, while composite
 * durations and paces keep a normal space between their groups and wrap only there. A Russian unit
 * such as "раз" then stays inside one log column at fontScale 2. The spoken phrase still names the
 * number and the unit together.
 */
@Composable
private fun TableDoseChip(part: DosePart, logged: Boolean) {
  val colors = MaterialTheme.colorScheme
  val segments = listOf(DoseSegment(part.value, part.unit, part.unitFirst)) + part.followers
  val qualifier = if (part.qualifier.isEmpty()) "" else " ${part.qualifier}"
  val number = AppTheme.numerals.chip.toSpanStyle()
  val text = buildAnnotatedString {
    segments.forEachIndexed { index, segment ->
      if (index > 0) append(' ')
      appendJoined(segment, number)
    }
    append(qualifier)
  }
  val spoken = buildString {
    segments.forEachIndexed { index, segment ->
      if (index > 0) append(' ')
      if (segment.unitFirst) {
        append(stringResource(UiR.string.value_with_unit, segment.unit, segment.value))
      } else {
        append(stringResource(UiR.string.value_with_unit, segment.value, segment.unit))
      }
    }
    append(qualifier)
  }
  Surface(
    color = if (logged) colors.primary else colors.surfaceContainerHighest,
    contentColor = if (logged) colors.onPrimary else colors.onSurface,
    shape = MaterialTheme.shapes.small,
    // One spoken phrase: the number and unit children must not be announced again.
    modifier = Modifier.clearAndSetSemantics { contentDescription = spoken },
  ) {
    val padding = Modifier.padding(horizontal = AppTheme.spacing.s, vertical = AppTheme.spacing.xs)
    if (!logged) {
      Text(text, style = MaterialTheme.typography.labelLarge, modifier = padding)
    } else {
      // Each group is one FlowRow child, so a wrapping row never separates a number from its unit.
      // Groups on one line keep a word space between them, as in the plan chip; a wrapped line
      // starts flush with no leading space.
      FlowRow(
        modifier = padding,
        horizontalArrangement =
          Arrangement.spacedBy(wordSpace(MaterialTheme.typography.labelLarge)),
        verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xxs),
      ) {
        segments.forEach { segment -> RollingSegment(segment, colors.onPrimary) }
        if (part.qualifier.isNotEmpty()) {
          Text(part.qualifier, style = MaterialTheme.typography.labelLarge)
        }
      }
    }
  }
}

/**
 * Width of one space in [style]; a lone trailing space measures zero, so it is taken between
 * letters.
 */
@Composable
private fun wordSpace(style: TextStyle): Dp {
  val measurer = rememberTextMeasurer()
  val density = LocalDensity.current
  val spaced = measurer.measure("a a", style).size.width
  val joined = measurer.measure("aa", style).size.width
  return with(density) { (spaced - joined).coerceAtLeast(0).toDp() }
}

/** One unbreakable group: the rolling number and its unit, each measured to its exact width. */
@Composable
private fun RollingSegment(segment: DoseSegment, contentColor: Color) {
  val measurer = rememberTextMeasurer()
  val density = LocalDensity.current
  val unitStyle = MaterialTheme.typography.labelLarge
  val numberStyle = AppTheme.numerals.chip.copy(color = contentColor)
  val unit = if (segment.unitFirst) "${segment.unit}$NBSP" else "$NBSP${segment.unit}"
  val unitWidth = with(density) { measurer.measure(unit, unitStyle).size.width.toDp() }
  val numberWidth =
    with(density) {
      measurer
        .measure(segment.value, numberStyle.copy(fontFeatureSettings = "tnum"))
        .size
        .width
        .toDp()
    }
  Row {
    if (segment.unitFirst) {
      Text(unit, style = unitStyle, maxLines = 1, modifier = Modifier.width(unitWidth))
    }
    RollingText(segment.value, style = numberStyle, modifier = Modifier.width(numberWidth))
    if (!segment.unitFirst) {
      Text(unit, style = unitStyle, maxLines = 1, modifier = Modifier.width(unitWidth))
    }
  }
}

private fun AnnotatedString.Builder.appendJoined(segment: DoseSegment, number: SpanStyle) {
  if (segment.unitFirst) {
    append(segment.unit)
    append(NBSP)
    withStyle(number) { append(segment.value) }
  } else {
    withStyle(number) { append(segment.value) }
    append(NBSP)
    append(segment.unit)
  }
}

@Preview
@Composable
private fun SetLogTablePreview() {
  AppTheme {
    Surface {
      SetLogTable(
        rows =
          listOf(
            SetRowUi(0, 0, "Back squat", 60.0, 5, 60.0, 5, true),
            SetRowUi(0, 1, "Back squat", 60.0, 5, 62.5, 5, true),
            SetRowUi(0, 2, "Back squat", 60.0, 5, null, null, false),
            SetRowUi(1, 0, "Push-up", null, 12, null, 12, true),
            SetRowUi(1, 1, "Push-up", null, 12, null, null, false),
          ),
        onTap = {},
        onLongPress = {},
      )
    }
  }
}

@Preview
@Composable
private fun CalorieLogTablePreview() {
  AppTheme {
    Surface {
      SetLogTable(
        rows =
          listOf(
            SetRowUi(
              0,
              0,
              "Air Bike (Calories)",
              null,
              null,
              null,
              null,
              false,
              plannedCalories = 15,
            ),
            SetRowUi(
              0,
              1,
              "Air Bike (Calories)",
              null,
              null,
              null,
              null,
              true,
              plannedCalories = 15,
            ),
          ),
        onTap = {},
        onLongPress = {},
      )
    }
  }
}

@Preview
@Composable
private fun RunLogTablePreview() {
  AppTheme {
    Surface {
      SetLogTable(
        rows =
          listOf(
            SetRowUi(
              itemIndex = 0,
              setIndex = 0,
              exerciseName = "Outdoor run",
              plannedKg = null,
              plannedReps = null,
              loggedKg = null,
              loggedReps = null,
              done = true,
              isRun = true,
              blockIndex = 0,
              plannedDistanceM = 2_100.0,
              plannedTimeSec = 720,
              loggedDistanceM = 2_100.0,
              loggedTimeSec = 690,
            ),
            SetRowUi(
              itemIndex = 0,
              setIndex = 1,
              exerciseName = "Outdoor run",
              plannedKg = null,
              plannedReps = null,
              loggedKg = null,
              loggedReps = null,
              done = false,
              isRun = true,
              blockIndex = 0,
              plannedDistanceM = 2_100.0,
              plannedTimeSec = 720,
            ),
          ),
        onTap = {},
        onLongPress = {},
      )
    }
  }
}
