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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.component.DoseChip
import com.nullnumber1.aifit.core.ui.label.doseParts
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R

private const val INDEX_WEIGHT = 1f
private const val DOSE_WEIGHT = 2.5f
private const val CHECK_WEIGHT = 0.5f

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
      TableHeading(stringResource(R.string.log_column_set), INDEX_WEIGHT)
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
      SetTableRow(row, onTap, onLongPress)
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

/** Plan is a neutral chip, the logged fact a bold primary one; both keep their unit words. */
@Composable
private fun RowScope.DoseCell(kg: Double?, reps: Int?, logged: Boolean, contentColor: Color) {
  val parts = doseParts(kg, reps)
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
