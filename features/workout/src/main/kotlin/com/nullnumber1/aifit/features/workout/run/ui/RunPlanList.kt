package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.R as CoreR
import com.nullnumber1.aifit.core.ui.component.DoseChipRow
import com.nullnumber1.aifit.core.ui.component.island.segmentedShape
import com.nullnumber1.aifit.core.ui.label.doseParts
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.model.ItemUi

/** Test hook: locates one planned set of one exercise in the run plan list. */
internal const val RUN_PLAN_SET_TAG = "run_plan_set"

/**
 * Plan-only list of the current block (F8, DESIGN.md "run-screen plan list"). Every exercise is a
 * heading over a segmented group of its planned sets; each segment repeats the prescribed dose as
 * chips. Nothing here is clickable: sets are not logged during the workout and the actual results
 * are collected in the debrief. A dose-free item gets one segment and no "No data" cell.
 */
@Composable
internal fun RunPlanList(items: List<ItemUi>, modifier: Modifier = Modifier) {
  Column(modifier.semantics { collectionInfo = CollectionInfo(items.size, 1) }) {
    items.forEach { item ->
      val parts = doseParts(item.item)
      val setsUnit = item.item.sets?.let { pluralStringResource(CoreR.plurals.dose_unit_sets, it) }
      // The set count is already the group's shape, so it is not repeated inside every segment.
      val dose = parts.filter { setsUnit == null || it.unit != setsUnit }
      val count = item.item.sets?.coerceAtLeast(1) ?: 1
      Text(
        item.name,
        style = MaterialTheme.typography.titleMedium,
        // The heading sits straight on the phase-tinted run screen, so it follows the phase colour.
        color = LocalContentColor.current,
        modifier =
          Modifier.padding(horizontal = AppTheme.spacing.m, vertical = AppTheme.spacing.xs)
            .semantics { heading() },
      )
      // Full-width segments give every chip room to show its number and unit at fontScale 2. Equal
      // narrow columns would clip a long dose such as "1 min 30 s rest" down to its number.
      Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xxs)) {
        repeat(count) { index ->
          Column(
            Modifier.fillMaxWidth()
              .clip(segmentedShape(index, count))
              .background(MaterialTheme.colorScheme.surface)
              .testTag("$RUN_PLAN_SET_TAG:${item.index}:$index")
              .padding(horizontal = AppTheme.spacing.m, vertical = AppTheme.spacing.xs),
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xxs),
          ) {
            Text(
              stringResource(R.string.run_plan_set, index + 1),
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            DoseChipRow(dose)
          }
        }
      }
    }
  }
}

@Preview(name = "Run plan list, light")
@Composable
private fun RunPlanListLightPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Light)) { Surface { RunPlanList(previewItems()) } }
}

@Preview(name = "Run plan list, dark")
@Composable
private fun RunPlanListDarkPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Dark)) { Surface { RunPlanList(previewItems()) } }
}

private fun previewItems() =
  listOf(
    sampleBlock().items[0].copy(item = sampleBlock().items[0].item.copy(restSec = 90)),
    sampleBlock().items[1],
  )
