package com.nullnumber1.aifit.features.workout.log

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.R as UiR
import com.nullnumber1.aifit.core.ui.component.RollingText
import com.nullnumber1.aifit.core.ui.label.DosePart
import com.nullnumber1.aifit.core.ui.label.DoseSegment
import com.nullnumber1.aifit.core.ui.label.doseParts
import com.nullnumber1.aifit.core.ui.label.formatNumber
import com.nullnumber1.aifit.core.ui.label.pacePart
import com.nullnumber1.aifit.core.ui.label.runTimePart
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R

private const val INDEX_WEIGHT = 1f
private const val DOSE_WEIGHT = 2.5f
private const val CHECK_WEIGHT = 0.5f

/** Tag of a logged run line, so a UI test can long press the round it needs. */
internal const val RUN_LOG_ROW_TAG = "run_log_row"

/** Dense, card-free set table of a strength block (F8). Tap logs the plan, long press edits it. */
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
      val firstColumn =
        if (rows.firstOrNull()?.isRun == true) R.string.log_column_round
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
          tint = MaterialTheme.colorScheme.onSurface,
        )
      }
    }
    HorizontalDivider()
    rows.forEachIndexed { index, row ->
      if (index == 0 || row.itemIndex != rows[index - 1].itemIndex) {
        Text(
          row.exerciseName,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
          modifier =
            Modifier.padding(
              horizontal = AppTheme.spacing.m,
              vertical = AppTheme.spacing.xs,
            ),
        )
      }
      if (row.isRun) {
        RunTableRow(row, index, onTap, onLongPress)
      } else {
        SetTableRow(row, index, onTap, onLongPress)
      }
      HorizontalDivider()
    }
  }
}

@Composable
private fun RowScope.TableHeading(text: String, weight: Float, tag: String) {
  Text(
    text,
    style = MaterialTheme.typography.labelMedium,
    color = MaterialTheme.colorScheme.onSurface,
    modifier = Modifier.weight(weight).testTag(tag),
  )
}

@Composable
private fun SetTableRow(
  row: SetRowUi,
  index: Int,
  onTap: (SetRowUi) -> Unit,
  onLongPress: (SetRowUi) -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val background = if (row.done) colors.secondaryContainer else colors.surface
  val content = if (row.done) colors.onSecondaryContainer else colors.onSurface
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .background(background)
        .heightIn(min = AppTheme.sizes.touchTarget)
        .combinedClickable(
          onClick = { onTap(row) },
          onClickLabel = stringResource(R.string.log_log_set),
          onLongClick = { onLongPress(row) },
          onLongClickLabel = stringResource(R.string.log_edit_set),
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
    DoseCell(row.plannedKg, row.plannedReps, logged = false, "set_log_cell_1")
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
  onTap: (SetRowUi) -> Unit,
  onLongPress: (SetRowUi) -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val background = if (row.done) colors.secondaryContainer else colors.surface
  val content = if (row.done) colors.onSecondaryContainer else colors.onSurface
  Row(
    modifier =
      Modifier.fillMaxWidth()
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
      runParts(row.plannedDistanceM, row.plannedTimeSec, paceSecondsPerKm = null),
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
  val distance = distanceM?.let { value ->
    if (value >= RunLogState.METERS_PER_KM && value % RunLogState.METERS_PER_KM == 0.0) {
      DosePart(formatNumber(value / RunLogState.METERS_PER_KM), km)
    } else {
      DosePart(formatNumber(value), metres)
    }
  }
  val time = timeSec?.takeIf { it > 0 }?.let { runTimePart(it) }
  return listOfNotNull(
    distance,
    time,
    paceSecondsPerKm?.let { pacePart(it, paceUnit) },
  )
}

/** Plan is a neutral chip, the logged fact a bold primary one; both keep their unit words. */
@Composable
private fun RowScope.DoseCell(kg: Double?, reps: Int?, logged: Boolean, tag: String) =
  DoseCell(doseParts(kg, reps), logged, tag)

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
 * A dose chip whose number and unit may wrap onto a second line: a Russian unit such as
 * "повторений" is wider than a column at fontScale 2 and must never be clipped or cross into the
 * neighbouring column. The spoken phrase still names the number and the unit together.
 */
@Composable
private fun TableDoseChip(part: DosePart, logged: Boolean) {
  val colors = MaterialTheme.colorScheme
  val segments = listOf(DoseSegment(part.value, part.unit, part.unitFirst)) + part.followers
  val number = AppTheme.numerals.chip.toSpanStyle()
  val text = buildAnnotatedString {
    segments.forEachIndexed { index, segment ->
      if (index > 0) append(' ')
      if (segment.unitFirst) {
        append(segment.unit)
        append(' ')
        withStyle(number) { append(segment.value) }
      } else {
        withStyle(number) { append(segment.value) }
        append(' ')
        append(segment.unit)
      }
    }
    if (part.qualifier.isNotEmpty()) append(' ').append(part.qualifier)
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
    if (part.qualifier.isNotEmpty()) append(' ').append(part.qualifier)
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
      // The logged number rolls in its own node; only the unit word wraps onto the next line.
      FlowRow(
        modifier = padding,
        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xxs),
        verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xxs),
      ) {
        segments.forEachIndexed { index, segment ->
          val gap = index != segments.lastIndex
          if (segment.unitFirst) {
            Text(
              buildAnnotatedString {
                append(segment.unit)
                append(' ')
                if (gap) append(' ')
              },
              style = MaterialTheme.typography.labelLarge,
            )
            RollingText(
              segment.value,
              style = AppTheme.numerals.chip.copy(color = colors.onPrimary),
            )
          } else {
            RollingText(
              segment.value,
              style = AppTheme.numerals.chip.copy(color = colors.onPrimary),
            )
            Text(
              buildAnnotatedString {
                append(' ')
                append(segment.unit)
                if (gap) append(' ')
              },
              style = MaterialTheme.typography.labelLarge,
            )
          }
        }
        if (part.qualifier.isNotEmpty()) {
          Text(
            buildAnnotatedString {
              append(' ')
              append(part.qualifier)
            },
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }
    }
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
