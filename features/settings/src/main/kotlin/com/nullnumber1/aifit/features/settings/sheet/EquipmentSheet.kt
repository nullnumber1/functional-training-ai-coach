package com.nullnumber1.aifit.features.settings.sheet

import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.ui.component.island.ChoiceRow
import com.nullnumber1.aifit.core.ui.component.island.IslandGroup
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.settings.R

/** Inventory edit: a secondary choice, so it opens as a bottom sheet. */
@Composable
fun EquipmentSheet(
  statuses: Map<Equipment, EquipmentStatus>,
  onStatus: (Equipment, EquipmentStatus) -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(onDismissRequest = onDismiss) {
    EquipmentSheetContent(statuses, onStatus)
  }
}

/** Sheet body without the modal window, so it can be previewed and captured in screenshots. */
@Composable
internal fun EquipmentSheetContent(
  statuses: Map<Equipment, EquipmentStatus>,
  onStatus: (Equipment, EquipmentStatus) -> Unit,
) {
  SheetBody(stringResource(R.string.settings_sheet_equipment_title)) {
    IslandGroup(title = null) {
      Equipment.entries
        .filter { it != Equipment.Bodyweight }
        .forEach { equipment ->
          row(key = equipment) {
            ChoiceRow(
              headline = stringResource(equipment.labelRes()),
              options = EquipmentStatus.entries,
              selected = statuses[equipment] ?: EquipmentStatus.Unverified,
              optionLabel = { stringResource(it.labelRes()) },
              onSelect = { status -> onStatus(equipment, status) },
            )
          }
        }
    }
  }
}

@Preview(name = "Equipment sheet")
@Composable
private fun EquipmentSheetPreview() {
  AppTheme { EquipmentSheet(emptyMap(), { _, _ -> }, {}) }
}
