package com.nullnumber1.aifit.features.settings.sheet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.ui.component.BadgeTone
import com.nullnumber1.aifit.core.ui.component.StatusBadge
import com.nullnumber1.aifit.core.ui.component.island.IslandGroup
import com.nullnumber1.aifit.core.ui.component.island.IslandRow
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.settings.R
import com.nullnumber1.aifit.features.settings.vm.EquipmentItemUi
import com.nullnumber1.aifit.features.settings.vm.PickerTarget
import com.nullnumber1.aifit.features.settings.vm.SettingsEvent

/** A secondary choice over the whole pool: suggestions first, then search, then a custom item. */
@Composable
fun EquipmentPickerSheet(
  target: PickerTarget,
  query: String,
  suggestions: List<EquipmentItemUi>,
  results: List<EquipmentItemUi>,
  selected: Set<EquipmentRef>,
  onEvent: (SettingsEvent) -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberEquipmentPickerSheetState(),
  ) {
    EquipmentPickerSheetContent(target, query, suggestions, results, selected, onEvent)
  }
}

/** The field and the action must stay above the keyboard: no partially expanded sheet. */
@Composable
internal fun rememberEquipmentPickerSheetState(): SheetState =
  rememberBottomSheetState(
    initialValue = SheetValue.Hidden,
    enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
  )

/** Sheet body without the modal window, so it can be previewed and captured in screenshots. */
@Composable
internal fun EquipmentPickerSheetContent(
  target: PickerTarget,
  query: String,
  suggestions: List<EquipmentItemUi>,
  results: List<EquipmentItemUi>,
  selected: Set<EquipmentRef>,
  onEvent: (SettingsEvent) -> Unit,
) {
  SheetBody(stringResource(R.string.settings_sheet_picker_title)) {
    OutlinedTextField(
      value = query,
      onValueChange = { onEvent(SettingsEvent.PickerQuery(it)) },
      label = { Text(stringResource(R.string.settings_equipment_search)) },
      singleLine = true,
      modifier = Modifier.fillMaxWidth().testTag(EquipmentPickerTags.SEARCH),
    )
    if (query.isBlank()) {
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
        verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
      ) {
        suggestions.forEach { item ->
          val checked = target is PickerTarget.Carried && item.ref in selected
          FilterChip(
            selected = checked,
            onClick = { onEvent(SettingsEvent.PickEquipment(item.ref)) },
            label = { Text(item.label()) },
            leadingIcon =
              if (checked) {
                { Icon(Icons.Default.Check, contentDescription = null) }
              } else null,
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
              ),
            border =
              FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = checked,
                borderColor = MaterialTheme.colorScheme.outlineVariant,
                selectedBorderColor = MaterialTheme.colorScheme.onSecondaryContainer,
                borderWidth = AppTheme.spacing.xxs,
                selectedBorderWidth = AppTheme.spacing.xxs,
              ),
            modifier =
              Modifier.heightIn(min = AppTheme.sizes.touchTarget)
                .testTag(EquipmentPickerTags.item(item.ref)),
          )
        }
      }
    } else {
      IslandGroup(title = null) {
        results.forEach { item ->
          row(item.ref.asText()) {
            IslandRow(
              headline = item.label(),
              supportingContent =
                if (item.ref in selected) {
                  {
                    StatusBadge(
                      label = stringResource(R.string.settings_equipment_added),
                      tone = BadgeTone.Tertiary,
                    )
                  }
                } else null,
              modifier = Modifier.testTag(EquipmentPickerTags.item(item.ref)),
              onClick = { onEvent(SettingsEvent.PickEquipment(item.ref)) },
            )
          }
        }
        if (results.isEmpty()) {
          row("custom") {
            IslandRow(
              headline = stringResource(R.string.settings_add_custom_equipment, query.trim()),
              leading = Icons.Default.Add,
              onClick = { onEvent(SettingsEvent.AddCustomEquipment) },
            )
          }
        }
      }
    }
    Button(onClick = { onEvent(SettingsEvent.ClosePicker) }, modifier = Modifier.fillMaxWidth()) {
      Text(stringResource(R.string.settings_picker_done))
    }
  }
}

/** Built-ins use the shared catalog names; custom items carry the name typed by the user. */
@Composable
internal fun EquipmentItemUi.label(): String =
  customName
    ?: when (val ref = ref) {
      is EquipmentRef.BuiltIn -> stringResource(ref.equipment.labelRes())
      is EquipmentRef.Custom -> ref.asText()
    }

/** Resolves a ref stored in an inventory using the pool already held in the screen state. */
@Composable
internal fun EquipmentRef.labelFor(pool: List<EquipmentItemUi>): String =
  when (this) {
    is EquipmentRef.BuiltIn -> stringResource(equipment.labelRes())
    is EquipmentRef.Custom -> pool.firstOrNull { it.ref == this }?.customName ?: asText()
  }

internal object EquipmentPickerTags {
  const val SEARCH = "equipment-picker-search"

  fun item(ref: EquipmentRef): String = "equipment-picker-item:${ref.asText()}"
}

@Preview(name = "Equipment picker sheet")
@Composable
private fun EquipmentPickerSheetPreview() {
  AppTheme {
    EquipmentPickerSheet(
      target = PickerTarget.Carried,
      query = "",
      suggestions =
        listOf(
          EquipmentItemUi(EquipmentRef.BuiltIn(Equipment.Kettlebell)),
          EquipmentItemUi(EquipmentRef.BuiltIn(Equipment.Band)),
        ),
      results = emptyList(),
      selected = setOf(EquipmentRef.BuiltIn(Equipment.Kettlebell)),
      onEvent = {},
      onDismiss = {},
    )
  }
}
