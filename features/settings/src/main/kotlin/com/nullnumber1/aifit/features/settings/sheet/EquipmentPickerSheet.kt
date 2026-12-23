package com.nullnumber1.aifit.features.settings.sheet

import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.FREE_TEXT_MAX_LENGTH
import com.nullnumber1.aifit.core.ui.component.AppModalBottomSheet
import com.nullnumber1.aifit.core.ui.place.EquipmentItemUi
import com.nullnumber1.aifit.core.ui.place.EquipmentPickerBody
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.settings.R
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
  placeName: String? = null,
) {
  AppModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberEquipmentPickerSheetState(),
  ) {
    EquipmentPickerSheetContent(target, query, suggestions, results, selected, onEvent, placeName)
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
  placeName: String? = null,
) {
  val title =
    when (target) {
      PickerTarget.Carried -> stringResource(R.string.settings_carried_equipment)
      is PickerTarget.Place -> stringResource(R.string.settings_sheet_picker_title)
    }
  // The carried picker is already named by its title; a place picker names the place under it.
  val subtitle = if (target is PickerTarget.Place) placeName?.takeIf { it.isNotBlank() } else null
  SheetBody(title, subtitle = subtitle) {
    EquipmentPickerBody(
      query = query,
      suggestions = suggestions,
      results = results,
      selected = selected,
      onQuery = { onEvent(SettingsEvent.PickerQuery(it)) },
      onPick = { onEvent(SettingsEvent.PickEquipment(it)) },
      onAddCustom = { onEvent(SettingsEvent.AddCustomEquipment) },
      onDone = { onEvent(SettingsEvent.ClosePicker) },
      markSuggestions = target is PickerTarget.Carried,
      maxQueryLength = FREE_TEXT_MAX_LENGTH,
    )
  }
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
