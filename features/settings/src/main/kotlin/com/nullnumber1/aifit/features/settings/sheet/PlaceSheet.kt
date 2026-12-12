package com.nullnumber1.aifit.features.settings.sheet

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ai.geocoding.GeocodingMatch
import com.nullnumber1.aifit.core.data.inventory.DefaultInventory
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.GeoPoint
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.component.BadgeTone
import com.nullnumber1.aifit.core.ui.component.ChoiceButtonGroup
import com.nullnumber1.aifit.core.ui.component.StatusBadge
import com.nullnumber1.aifit.core.ui.component.island.IslandGroup
import com.nullnumber1.aifit.core.ui.component.island.IslandRow
import com.nullnumber1.aifit.core.ui.component.island.SwitchRow
import com.nullnumber1.aifit.core.ui.label.displayText
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.settings.R
import com.nullnumber1.aifit.features.settings.vm.EquipmentItemUi
import com.nullnumber1.aifit.features.settings.vm.LocationSearchUi
import com.nullnumber1.aifit.features.settings.vm.PlaceDraft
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
  locationQuery: String = "",
  locationSearch: LocationSearchUi = LocationSearchUi.Idle,
  confirmDelete: Boolean = false,
) {
  val sheetState = rememberPlaceSheetState()
  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    PlaceSheetContent(
      draft,
      canDelete,
      onEvent,
      pool = pool,
      showDelete = showDelete,
      locationQuery = locationQuery,
      locationSearch = locationSearch,
      confirmDelete = confirmDelete,
    )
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
  locationQuery: String = "",
  locationSearch: LocationSearchUi = LocationSearchUi.Idle,
  confirmDelete: Boolean = false,
) {
  SheetBody(
    stringResource(
      if (showDelete) R.string.settings_sheet_place_title
      else R.string.settings_sheet_new_place_title,
    ),
  ) {
    // Only a real focus loss commits the name, not the unfocused state of the first composition.
    var nameFocused by remember { mutableStateOf(false) }
    OutlinedTextField(
      value = draft.name,
      onValueChange = { onEvent(SettingsEvent.PlaceName(it)) },
      label = { Text(stringResource(R.string.settings_place_name)) },
      isError = draft.nameError,
      supportingText =
        if (draft.nameError) {
          { Text(stringResource(R.string.settings_place_name_required)) }
        } else null,
      singleLine = true,
      modifier =
        Modifier.fillMaxWidth().testTag(PlaceSheetTags.NAME).onFocusChanged {
          if (nameFocused && !it.isFocused) onEvent(SettingsEvent.PlaceNameDone)
          nameFocused = it.isFocused
        },
    )
    ChoiceButtonGroup(
      options = PlaceType.entries,
      selected = draft.type,
      optionLabel = { stringResource(it.labelRes()) },
      optionDescription = { stringResource(it.labelRes()) },
      onSelect = { onEvent(SettingsEvent.PlaceTypeChanged(it)) },
    )
    SwitchRow(
      headline = stringResource(R.string.settings_weather_matters),
      checked = draft.weatherMatters,
      onCheckedChange = { onEvent(SettingsEvent.WeatherMatters(it)) },
    )
    LocationSection(draft.location, locationQuery, locationSearch, onEvent)
    IslandGroup(title = stringResource(R.string.settings_inventory)) {
      draft.inventory.forEach { (ref, status) ->
        row(ref.asText()) {
          val label = ref.labelFor(pool)
          IslandRow(
            headline = label,
            supportingContent = {
              StatusBadge(label = stringResource(status.labelRes()), tone = status.tone())
            },
            modifier = Modifier.testTag(PlaceSheetTags.inventoryItem(ref)),
            trailing = {
              IconButton(onClick = { onEvent(SettingsEvent.PlaceItemRemoved(ref)) }) {
                Icon(
                  Icons.Default.Close,
                  contentDescription = stringResource(R.string.settings_remove_equipment, label),
                )
              }
            },
            onClick = {
              val next =
                if (status == EquipmentStatus.Available) EquipmentStatus.Unverified
                else EquipmentStatus.Available
              onEvent(SettingsEvent.PlaceItemStatus(ref, next))
            },
          )
        }
      }
    }
    Button(
      onClick = { onEvent(SettingsEvent.OpenPicker(targetFor(draft))) },
      modifier = Modifier.fillMaxWidth().testTag(PlaceSheetTags.ADD_EQUIPMENT),
    ) {
      Text(stringResource(R.string.settings_add_equipment))
    }
    if (showDelete) {
      OutlinedButton(
        onClick = { onEvent(SettingsEvent.DeletePlace) },
        enabled = canDelete,
        modifier = Modifier.fillMaxWidth().testTag(PlaceSheetTags.DELETE),
      ) {
        Text(stringResource(R.string.settings_delete_place))
      }
      if (!canDelete) {
        Text(stringResource(R.string.settings_delete_place_last))
      }
    }
    SaveButton(
      onClick = { onEvent(SettingsEvent.SavePlace) },
      modifier = Modifier.fillMaxWidth(),
      enabled = draft.name.isNotBlank(),
    )
  }
  if (confirmDelete) {
    // The default gym is shown under a localized name in the places list; use it here too.
    val displayName =
      if (draft.name == DefaultInventory.GYM_NAME) stringResource(R.string.settings_gym)
      else draft.name
    PlaceDeleteDialog(
      placeName = displayName,
      onConfirm = { onEvent(SettingsEvent.DeletePlaceConfirm) },
      onDismiss = { onEvent(SettingsEvent.DeletePlaceDismiss) },
    )
  }
}

/** Destructive confirmation: the inventory goes with the place, so a tap cannot delete it. */
@Composable
internal fun PlaceDeleteDialog(
  placeName: String,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = modifier.testTag(PlaceDeleteTags.DIALOG),
    title = {
      Text(
        text = stringResource(R.string.settings_place_delete_title, placeName),
        modifier = Modifier.testTag(PlaceDeleteTags.TITLE),
      )
    },
    text = {
      Text(
        text = stringResource(R.string.settings_place_delete_body),
        modifier = Modifier.testTag(PlaceDeleteTags.TEXT),
      )
    },
    confirmButton = {
      TextButton(
        onClick = onConfirm,
        modifier =
          Modifier.heightIn(min = AppTheme.sizes.touchTarget).testTag(PlaceDeleteTags.CONFIRM),
      ) {
        Text(stringResource(R.string.settings_place_delete_confirm))
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier =
          Modifier.heightIn(min = AppTheme.sizes.touchTarget).testTag(PlaceDeleteTags.DISMISS),
      ) {
        Text(stringResource(R.string.settings_place_delete_dismiss))
      }
    },
  )
}

/** Coarse position, keyless search and its progress and error states (F17). */
@Composable
internal fun LocationSection(
  location: GeoPoint?,
  query: String,
  search: LocationSearchUi,
  onEvent: (SettingsEvent) -> Unit,
) {
  val locale = LocalResources.current.configuration.locales[0]
  IslandGroup(title = stringResource(R.string.settings_place_location)) {
    row("use-current") {
      IslandRow(
        headline = stringResource(R.string.settings_location_use_current),
        leading = Icons.Default.LocationOn,
        modifier = Modifier.testTag(PlaceSheetTags.USE_CURRENT),
        onClick = { onEvent(SettingsEvent.UseCurrentLocation) },
      )
    }
    row("value") {
      IslandRow(
        headline = location?.displayText(locale) ?: stringResource(R.string.settings_not_set),
        supporting = if (location != null) stringResource(R.string.settings_location_set) else null,
        modifier = Modifier.testTag(PlaceSheetTags.LOCATION_VALUE),
        trailing =
          if (location != null) {
            {
              IconButton(
                onClick = { onEvent(SettingsEvent.ClearLocation) },
                modifier = Modifier.testTag(PlaceSheetTags.CLEAR_LOCATION),
              ) {
                Icon(
                  Icons.Default.Close,
                  contentDescription = stringResource(R.string.settings_location_clear),
                )
              }
            }
          } else null,
      )
    }
    row("query") {
      OutlinedTextField(
        value = query,
        onValueChange = { onEvent(SettingsEvent.LocationQuery(it)) },
        label = { Text(stringResource(R.string.settings_location_search)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions =
          KeyboardActions(onSearch = { onEvent(SettingsEvent.LocationQuery(query)) }),
        modifier = Modifier.fillMaxWidth().testTag(PlaceSheetTags.LOCATION_SEARCH),
      )
    }
    when (search) {
      LocationSearchUi.Idle -> Unit
      LocationSearchUi.Loading ->
        row("progress") {
          LoadingIndicator(modifier = Modifier.testTag(PlaceSheetTags.LOCATION_PROGRESS))
        }
      is LocationSearchUi.Results ->
        search.matches.forEach { match ->
          row("match-${match.name}") {
            val region = match.region
            val country = match.country
            IslandRow(
              headline = match.name,
              supportingContent = {
                Column {
                  if (region != null) Text(region)
                  if (country != null) Text(country)
                }
              },
              modifier = Modifier.testTag(PlaceSheetTags.locationResult(match.name)),
              onClick = { onEvent(SettingsEvent.PickLocation(match)) },
            )
          }
        }
      LocationSearchUi.Empty ->
        row("empty") { Text(stringResource(R.string.settings_location_not_found)) }
      LocationSearchUi.Error ->
        row("error") {
          Column {
            Text(stringResource(R.string.settings_location_error))
            TextButton(
              onClick = { onEvent(SettingsEvent.LocationQuery(query)) },
              modifier = Modifier.testTag(PlaceSheetTags.RETRY_LOCATION),
            ) {
              Text(stringResource(R.string.settings_location_retry))
            }
          }
        }
      LocationSearchUi.Denied ->
        row("denied") { Text(stringResource(R.string.settings_location_denied)) }
      LocationSearchUi.Unavailable ->
        row("unavailable") { Text(stringResource(R.string.settings_location_unavailable)) }
    }
  }
}

private fun targetFor(draft: PlaceDraft) =
  com.nullnumber1.aifit.features.settings.vm.PickerTarget.Place(draft.id)

internal object PlaceSheetTags {
  const val NAME = "place-sheet-name"
  const val ADD_EQUIPMENT = "place-sheet-add-equipment"
  const val DELETE = "place-sheet-delete"
  const val USE_CURRENT = "place-sheet-use-current"
  const val LOCATION_VALUE = "place-sheet-location-value"
  const val CLEAR_LOCATION = "place-sheet-clear-location"
  const val LOCATION_SEARCH = "place-sheet-location-search"
  const val LOCATION_PROGRESS = "place-sheet-location-progress"
  const val RETRY_LOCATION = "place-sheet-retry-location"

  fun inventoryItem(ref: EquipmentRef): String = "place-sheet-item:${ref.asText()}"

  fun locationResult(name: String): String = "place-sheet-location-result:$name"
}

internal object PlaceDeleteTags {
  const val DIALOG = "place-delete-dialog"
  const val TITLE = "place-delete-title"
  const val TEXT = "place-delete-text"
  const val CONFIRM = "place-delete-confirm"
  const val DISMISS = "place-delete-dismiss"
}

private fun EquipmentStatus.tone() =
  when (this) {
    EquipmentStatus.Available -> BadgeTone.Primary
    EquipmentStatus.Missing -> BadgeTone.Neutral
    EquipmentStatus.Unverified -> BadgeTone.Tertiary
  }

private fun PlaceType.labelRes() =
  when (this) {
    PlaceType.Gym -> R.string.settings_place_type_gym
    PlaceType.Home -> R.string.settings_place_type_home
    PlaceType.Outdoors -> R.string.settings_place_type_outdoors
    PlaceType.OutdoorPark -> R.string.settings_place_type_outdoor_park
  }

@Preview(name = "Place location")
@Composable
private fun PlaceLocationPreview() {
  AppTheme {
    LocationSection(
      location = GeoPoint(52.52, 13.41),
      query = "Berlin",
      search =
        LocationSearchUi.Results(
          listOf(GeocodingMatch("Berlin", "Berlin", "Germany", GeoPoint(52.52, 13.405))),
        ),
      onEvent = {},
    )
  }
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
          inventory =
            mapOf(
              EquipmentRef.BuiltIn(com.nullnumber1.aifit.core.model.Equipment.Barbell) to
                EquipmentStatus.Available,
            ),
        ),
      canDelete = true,
      showDelete = true,
      pool = emptyList(),
      onEvent = {},
      onDismiss = {},
    )
  }
}

@Preview(name = "Place delete confirmation, light")
@Composable
private fun PlaceDeleteDialogLightPreview() =
  AppTheme(ThemeSettings(mode = ThemeMode.Light)) { PlaceDeleteDialog("Gym", {}, {}) }

@Preview(name = "Place delete confirmation, dark")
@Composable
private fun PlaceDeleteDialogDarkPreview() =
  AppTheme(ThemeSettings(mode = ThemeMode.Dark)) { PlaceDeleteDialog("Gym", {}, {}) }
