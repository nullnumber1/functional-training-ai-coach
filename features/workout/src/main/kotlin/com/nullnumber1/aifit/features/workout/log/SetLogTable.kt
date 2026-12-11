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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.component.DoseChip
import com.nullnumber1.aifit.core.ui.label.DosePart
import com.nullnumber1.aifit.core.ui.label.DoseSegment
import com.nullnumber1.aifit.core.ui.label.doseParts
import com.nullnumber1.aifit.core.ui.label.formatNumber
import com.nullnumber1.aifit.core.ui.label.pacePart
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R

private const val INDEX_WEIGHT = 1f
private const val DOSE_WEIGHT = 2.5f
private const val CHECK_WEIGHT = 0.5f

/** Tag of a logged run line, so a UI test can long press the round it needs. */
internal const val RUN_LOG_ROW_TAG = "run_log_row"

private const val SECONDS_PER_MINUTE = 60

/** Dense, card-free set table of a strength block (F8). Tap logs the plan, long press edits it. */
@Composable
fun SetLogTable(
  rows: List<SetRowUi>,
  onTap: (SetRowUi) -> Unit,
  onLongPress: (SetRowUi) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier) {
    Row(
      Modifier.fillMaxWidth()
        .padding(horizontal = AppTheme.spacing.m, vertical = AppTheme.spacing.xs),
    ) {
      val firstColumn =
        if (rows.firstOrNull()?.isRun == true) R.string.log_column_round
        else R.string.log_column_set
      TableHeading(stringResource(firstColumn), INDEX_WEIGHT)
      TableHeading(stringResource(R.string.log_column_plan), DOSE_WEIGHT)
      TableHeading(stringResource(R.string.log_column_fact), DOSE_WEIGHT)
      // A glyph stays legible at fontScale 2; the word "Done" split into single letters.
      Box(Modifier.weight(CHECK_WEIGHT), contentAlignment = Alignment.Center) {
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
      if (row.isRun) RunTableRow(row, onTap, onLongPress) else SetTableRow(row, onTap, onLongPress)
      HorizontalDivider()
    }
  }
}

@Composable
private fun RowScope.TableHeading(text: String, weight: Float) {
  Text(
    text,
    style = MaterialTheme.typography.labelMedium,
    color = MaterialTheme.colorScheme.onSurface,
    modifier = Modifier.weight(weight),
  )
}

@Composable
private fun SetTableRow(row: SetRowUi, onTap: (SetRowUi) -> Unit, onLongPress: (SetRowUi) -> Unit) {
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
        .padding(horizontal = AppTheme.spacing.m, vertical = AppTheme.spacing.xs),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      (row.setIndex + 1).toString(),
      style = AppTheme.numerals.metric,
      color = if (row.done) content else colors.primary,
      modifier = Modifier.weight(INDEX_WEIGHT),
    )
    DoseCell(row.plannedKg, row.plannedReps, logged = false, contentColor = content)
    DoseCell(row.loggedKg, row.loggedReps, logged = true, contentColor = content)
    if (row.done) {
      Icon(
        Icons.Default.Check,
        contentDescription = stringResource(R.string.log_set_done),
        tint = content,
        modifier = Modifier.weight(CHECK_WEIGHT),
      )
    } else {
      Spacer(Modifier.weight(CHECK_WEIGHT))
    }
  }
}

/** One run round: tap logs the prescription, long press opens the distance and time editor. */
@Composable
private fun RunTableRow(row: SetRowUi, onTap: (SetRowUi) -> Unit, onLongPress: (SetRowUi) -> Unit) {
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
        .padding(horizontal = AppTheme.spacing.m, vertical = AppTheme.spacing.xs),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      (row.setIndex + 1).toString(),
      style = AppTheme.numerals.metric,
      color = if (row.done) content else colors.primary,
      modifier = Modifier.weight(INDEX_WEIGHT),
    )
    DoseCell(
      runParts(row.plannedDistanceM, row.plannedTimeSec, paceSecondsPerKm = null),
      logged = false,
      contentColor = content,
    )
    DoseCell(
      runParts(row.loggedDistanceM, row.loggedTimeSec, row.loggedPace),
      logged = true,
      contentColor = content,
    )
    if (row.done) {
      Icon(
        Icons.Default.Check,
        contentDescription = stringResource(R.string.log_set_done),
        tint = content,
        modifier = Modifier.weight(CHECK_WEIGHT),
      )
    } else {
      Spacer(Modifier.weight(CHECK_WEIGHT))
    }
  }
}

/** Run distances read in km for whole kilometres and in m otherwise; pace has its own chip. */
@Composable
private fun runParts(distanceM: Double?, timeSec: Int?, paceSecondsPerKm: Long?): List<DosePart> {
  val km = stringResource(R.string.log_unit_km)
  val metres = stringResource(R.string.log_unit_m)
  val minutes = stringResource(R.string.log_unit_minutes_short)
  val seconds = stringResource(R.string.log_unit_seconds_short)
  val paceUnit = stringResource(R.string.log_pace_unit)
  val distance = distanceM?.let { value ->
    if (value >= RunLogState.METERS_PER_KM && value % RunLogState.METERS_PER_KM == 0.0) {
      DosePart(formatNumber(value / RunLogState.METERS_PER_KM), km)
    } else {
      DosePart(formatNumber(value), metres)
    }
  }
  val time =
    timeSec
      ?.takeIf { it > 0 }
      ?.let { value ->
        val wholeMinutes = value / SECONDS_PER_MINUTE
        val remainder = value % SECONDS_PER_MINUTE
        when {
          wholeMinutes == 0 -> DosePart(value.toString(), seconds)
          remainder == 0 -> DosePart(wholeMinutes.toString(), minutes)
          else ->
            DosePart(
              wholeMinutes.toString(),
              minutes,
              followers = listOf(DoseSegment(remainder.toString(), seconds)),
            )
        }
      }
  return listOfNotNull(
    distance,
    time,
    paceSecondsPerKm?.let { pacePart(it, paceUnit) },
  )
}

/** Plan is a neutral chip, the logged fact a bold primary one; both keep their unit words. */
@Composable
private fun RowScope.DoseCell(kg: Double?, reps: Int?, logged: Boolean, contentColor: Color) =
  DoseCell(doseParts(kg, reps), logged, contentColor)

@Composable
private fun RowScope.DoseCell(parts: List<DosePart>, logged: Boolean, contentColor: Color) {
  if (parts.isEmpty()) {
    Text(
      stringResource(R.string.log_unknown),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.weight(DOSE_WEIGHT),
    )
    return
  }
  FlowRow(
    modifier = Modifier.weight(DOSE_WEIGHT),
    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xxs),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xxs),
  ) {
    parts.forEach { part ->
      DoseChip(
        part,
        containerColor =
          if (logged) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor =
          if (logged) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        rollNumbers = logged,
      )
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
