package com.nullnumber1.aifit.features.settings.sheet

import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.component.island.IslandGroup
import com.nullnumber1.aifit.core.ui.component.island.IslandRow
import com.nullnumber1.aifit.core.ui.place.PlaceDraft
import com.nullnumber1.aifit.core.ui.place.PlaceEditorBody
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.settings.R
import com.nullnumber1.aifit.features.settings.vm.EquipmentItemUi
import com.nullnumber1.aifit.features.settings.vm.SettingsEvent

/** One place and its inventory; a secondary choice, so it opens as a bottom sheet. */
@Composable
fun PlaceSheet(
  draft: PlaceDraft,
  canDelete: Boolean,
  showDelete: Boolean,
  pool: List<EquipmentItemUi>,
  onEvent: (SettingsEvent) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberPlaceSheetState()
  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    PlaceSheetContent(draft, canDelete, onEvent, pool = pool, showDelete = showDelete)
  }
}

/** The name field and Save stay above the keyboard: no partially expanded sheet. */
@Composable
internal fun rememberPlaceSheetState(): SheetState =
  rememberBottomSheetState(
    initialValue = SheetValue.Hidden,
    enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
  )

/** Sheet body without the modal window, so it can be previewed and captured in screenshots. */
@Composable
internal fun PlaceSheetContent(
  draft: PlaceDraft,
  canDelete: Boolean,
  onEvent: (SettingsEvent) -> Unit,
  pool: List<EquipmentItemUi> = emptyList(),
  showDelete: Boolean = true,
) {
  SheetBody(
    stringResource(
      if (showDelete) R.string.settings_sheet_place_title
      else R.string.settings_sheet_new_place_title,
    ),
  ) {
    PlaceEditorBody(
      draft = draft,
      pool = pool,
      onName = { onEvent(SettingsEvent.PlaceName(it)) },
      onNameDone = { onEvent(SettingsEvent.PlaceNameDone) },
      onType = { onEvent(SettingsEvent.PlaceTypeChanged(it)) },
      onWeather = { onEvent(SettingsEvent.WeatherMatters(it)) },
      onAddEquipment = {
        onEvent(
          SettingsEvent.OpenPicker(
            com.nullnumber1.aifit.features.settings.vm.PickerTarget.Place(draft.id),
          ),
        )
      },
      onRemoveItem = { onEvent(SettingsEvent.PlaceItemRemoved(it)) },
      onItemStatus = { ref, status -> onEvent(SettingsEvent.PlaceItemStatus(ref, status)) },
      onDelete = { onEvent(SettingsEvent.DeletePlace) },
      onSave = { onEvent(SettingsEvent.SavePlace) },
      showDelete = showDelete,
      canDelete = canDelete,
      locationRow = {
        IslandGroup(title = null) {
          row("location") {
            IslandRow(
              headline = stringResource(R.string.settings_place_location),
              supporting = stringResource(R.string.settings_place_location_later),
            )
          }
        }
      },
    )
  }
}

internal object PlaceSheetTags {
  const val NAME = "place-sheet-name"
  const val ADD_EQUIPMENT = "place-sheet-add-equipment"
  const val DELETE = "place-sheet-delete"

  fun inventoryItem(ref: EquipmentRef): String = "place-sheet-item:${ref.asText()}"
}

@Preview(name = "Place sheet")
@Composable
private fun PlaceSheetPreview() {
  AppTheme {
    PlaceSheet(
      draft =
        PlaceDraft(
          id = "gym",
          name = "Gym",
          type = PlaceType.Gym,
          weatherMatters = false,
          inventory = mapOf(EquipmentRef.BuiltIn(Equipment.Barbell) to EquipmentStatus.Available),
        ),
      canDelete = true,
      showDelete = true,
      pool = emptyList(),
      onEvent = {},
      onDismiss = {},
    )
  }
}
