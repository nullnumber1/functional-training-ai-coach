package com.nullnumber1.aifit.features.catalog.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.ui.component.AppModalBottomSheet
import com.nullnumber1.aifit.core.ui.component.SectionHeader
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.core.ui.modifier.sheetBottomInset
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.catalog.R
import com.nullnumber1.aifit.features.catalog.sampleCatalogContent

internal const val FILTER_SHEET_HEADER_TAG = "catalog_filter_sheet_header"
internal const val FILTER_CHIP_ICON_TAG = "catalog_filter_chip_icon"
internal const val CLEAR_FILTERS_ICON_TAG = "catalog_clear_filters_icon"

/** Secondary choice is a sheet, never a dialog. */
@Composable
internal fun FilterSheet(
  filter: CatalogFilter,
  patternCounts: Map<MovementPattern, Int>,
  equipmentCounts: Map<Equipment, Int>,
  onTogglePattern: (MovementPattern) -> Unit,
  onToggleEquipment: (Equipment) -> Unit,
  onClear: () -> Unit,
  onDismiss: () -> Unit,
  sheetState: SheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden),
) {
  AppModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    FilterSheetContent(
      filter,
      patternCounts,
      equipmentCounts,
      onTogglePattern,
      onToggleEquipment,
      onClear,
    )
  }
}

/**
 * Sheet body: a selected filter chip carries a check, and every chip carries the count of matching
 * rows (Voice technique 12). The header badge and the clear action follow the selected chips.
 */
@Composable
fun FilterSheetContent(
  filter: CatalogFilter,
  patternCounts: Map<MovementPattern, Int>,
  equipmentCounts: Map<Equipment, Int>,
  onTogglePattern: (MovementPattern) -> Unit,
  onToggleEquipment: (Equipment) -> Unit,
  onClear: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val activeFilters = filter.patterns.size + filter.equipment.size
  val chips =
    FilterChipDefaults.filterChipColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
      labelColor = MaterialTheme.colorScheme.onSurface,
      iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
      selectedContainerColor = MaterialTheme.colorScheme.primary,
      selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
      selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
      selectedTrailingIconColor = MaterialTheme.colorScheme.onPrimary,
    )
  // A null count (no key in the host map) draws the chip without a number.
  val option: @Composable (String, Int?, Boolean, () -> Unit) -> Unit =
    { label, count, selected, toggle ->
      val description =
        if (count == null) label
        else pluralStringResource(R.plurals.catalog_filter_option_description, count, label, count)
      FilterChip(
        selected = selected,
        onClick = toggle,
        // An unselected chip has no icon: the check marks the choice, a generic list icon says
        // nothing about it.
        leadingIcon =
          if (selected) {
            {
              Icon(
                Icons.Default.Check,
                contentDescription = null,
                modifier = Modifier.testTag(FILTER_CHIP_ICON_TAG),
              )
            }
          } else null,
        trailingIcon = count?.let { { Text(it.toString(), style = AppTheme.numerals.chip) } },
        label = { Text(label) },
        colors = chips,
        modifier =
          Modifier.heightIn(min = AppTheme.sizes.touchTarget).semantics {
            contentDescription = description
          },
      )
    }
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(AppTheme.spacing.l)
        .sheetBottomInset(),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
  ) {
    SectionHeader(
      stringResource(R.string.catalog_filters_title),
      count = activeFilters.takeIf { it > 0 },
      modifier = Modifier.testTag(FILTER_SHEET_HEADER_TAG),
    )
    Text(
      stringResource(R.string.catalog_filter_patterns),
      style = MaterialTheme.typography.titleMedium,
    )
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
      verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
    ) {
      MovementPattern.entries.forEach { pattern ->
        option(
          stringResource(pattern.labelRes()),
          patternCounts[pattern],
          pattern in filter.patterns,
        ) {
          onTogglePattern(pattern)
        }
      }
    }
    Text(
      stringResource(R.string.catalog_filter_equipment),
      style = MaterialTheme.typography.titleMedium,
    )
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
      verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
    ) {
      Equipment.entries.forEach { item ->
        option(
          stringResource(item.labelRes()),
          equipmentCounts[item],
          item in filter.equipment,
        ) {
          onToggleEquipment(item)
        }
      }
    }
    // The button stays in the layout when there is nothing to clear, only disabled: hiding it
    // would move the rest of the sheet when the first chip is selected.
    Button(
      onClick = onClear,
      enabled = activeFilters > 0,
      modifier = Modifier.fillMaxWidth().heightIn(min = AppTheme.sizes.primaryAction),
      shape = MaterialTheme.shapes.extraLarge,
    ) {
      Icon(
        Icons.Default.Clear,
        contentDescription = null,
        modifier = Modifier.testTag(CLEAR_FILTERS_ICON_TAG),
      )
      Spacer(Modifier.width(AppTheme.spacing.xs))
      Text(
        stringResource(R.string.catalog_clear_filters),
        style = MaterialTheme.typography.titleMedium,
      )
    }
  }
}

@Preview
@Composable
private fun FilterSheetContentPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
    Surface {
      FilterSheetContent(
        filter = CatalogFilter(patterns = setOf(MovementPattern.Squat)),
        patternCounts = sampleCatalogContent().patternCounts,
        equipmentCounts = sampleCatalogContent().equipmentCounts,
        onTogglePattern = {},
        onToggleEquipment = {},
        onClear = {},
      )
    }
  }
}
