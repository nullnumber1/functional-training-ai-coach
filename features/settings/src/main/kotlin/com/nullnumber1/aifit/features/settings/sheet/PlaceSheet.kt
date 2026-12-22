package com.nullnumber1.aifit.features.settings.sheet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ai.geocoding.GeocodingMatch
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.FREE_TEXT_MAX_LENGTH
import com.nullnumber1.aifit.core.model.GeoPoint
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.component.AppModalBottomSheet
import com.nullnumber1.aifit.core.ui.component.ShapedIcon
import com.nullnumber1.aifit.core.ui.component.island.IslandGroup
import com.nullnumber1.aifit.core.ui.component.island.IslandGroupScope
import com.nullnumber1.aifit.core.ui.component.island.IslandRow
import com.nullnumber1.aifit.core.ui.component.island.islandRowAnchor
import com.nullnumber1.aifit.core.ui.component.keepCursorClearOfFades
import com.nullnumber1.aifit.core.ui.component.rememberLimitedInput
import com.nullnumber1.aifit.core.ui.label.displayText
import com.nullnumber1.aifit.core.ui.place.PlaceDraft
import com.nullnumber1.aifit.core.ui.place.PlaceEditorBody
import com.nullnumber1.aifit.core.ui.place.placeDisplayName
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.settings.R
import com.nullnumber1.aifit.features.settings.vm.EquipmentItemUi
import com.nullnumber1.aifit.features.settings.vm.LocationSearchUi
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
  AppModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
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
  val scrollState = rememberScrollState()
  SheetBody(
    stringResource(
      if (showDelete) R.string.settings_sheet_place_title
      else R.string.settings_sheet_new_place_title,
    ),
    scrollState = scrollState,
    scrolledModifier = Modifier.keepCursorClearOfFades(scrollState),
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
      onInventoryNote = { onEvent(SettingsEvent.PlaceInventoryNote(it)) },
      onInventoryNoteDone = { onEvent(SettingsEvent.PlaceInventoryNoteDone) },
      onDelete = { onEvent(SettingsEvent.DeletePlace) },
      onSave = { onEvent(SettingsEvent.SavePlace) },
      showDelete = showDelete,
      canDelete = canDelete,
      locationRow = {
        LocationSection(draft.location, locationQuery, locationSearch, onEvent)
      },
      viewportHeight = { scrollState.viewportSize },
    )
  }
  if (confirmDelete) {
    // The places list and this confirmation show the same name for the same place.
    val displayName = placeDisplayName(draft.name, draft.type)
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
  IslandGroup(title = stringResource(R.string.settings_place_location)) {
    row("use-current") {
      IslandRow(
        headline = stringResource(R.string.settings_location_use_current),
        leadingContent = {
          ShapedIcon(Icons.Default.LocationOn, modifier = Modifier.islandRowAnchor())
        },
        trailing = currentLocationTrailing(search),
        modifier = Modifier.testTag(PlaceSheetTags.USE_CURRENT),
        onClick = currentLocationClick(search, onEvent),
        avoidCrowdedTrailing = true,
      )
    }
    currentLocationFeedback(search, onEvent)
    row("pick-map") {
      IslandRow(
        headline = stringResource(R.string.settings_location_pick_map),
        leadingContent = { ShapedIcon(Icons.Default.Place, modifier = Modifier.islandRowAnchor()) },
        modifier = Modifier.testTag(PlaceSheetTags.PICK_ON_MAP),
        onClick = { onEvent(SettingsEvent.OpenMap()) },
        avoidCrowdedTrailing = true,
      )
    }
    row("value") {
      IslandRow(
        headline = location?.displayText() ?: stringResource(R.string.settings_not_set),
        supporting = if (location != null) stringResource(R.string.settings_location_set) else null,
        leadingContent = {
          ShapedIcon(Icons.Default.LocationOn, modifier = Modifier.islandRowAnchor())
        },
        modifier = Modifier.testTag(PlaceSheetTags.LOCATION_VALUE),
        avoidCrowdedTrailing = true,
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
    contentRow("query") {
      val input =
        rememberLimitedInput(query, FREE_TEXT_MAX_LENGTH) {
          onEvent(SettingsEvent.LocationQuery(it))
        }
      OutlinedTextField(
        value = input.value,
        onValueChange = input.onValueChange,
        label = { Text(stringResource(R.string.settings_location_search)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions =
          KeyboardActions(onSearch = { onEvent(SettingsEvent.SubmitLocationSearch) }),
        modifier = Modifier.fillMaxWidth().testTag(PlaceSheetTags.LOCATION_SEARCH),
      )
    }
    when (search) {
      LocationSearchUi.Idle,
      LocationSearchUi.CurrentLocationLoading,
      LocationSearchUi.Denied,
      LocationSearchUi.Unavailable,
      LocationSearchUi.LocationOff -> Unit
      LocationSearchUi.Loading ->
        contentRow("progress") {
          LoadingIndicator(modifier = Modifier.testTag(PlaceSheetTags.LOCATION_PROGRESS))
        }
      is LocationSearchUi.Results ->
        search.matches.forEach { match ->
          row("match-${match.name}") {
            val region = match.region
            val country = match.country
            IslandRow(
              headline = match.name,
              leadingContent = {
                ShapedIcon(Icons.Default.Place, modifier = Modifier.islandRowAnchor())
              },
              supportingContent = {
                Column {
                  if (region != null) Text(region)
                  if (country != null) Text(country)
                }
              },
              modifier = Modifier.testTag(PlaceSheetTags.locationResult(match.name)),
              onClick = { onEvent(SettingsEvent.PickLocation(match)) },
              avoidCrowdedTrailing = true,
            )
          }
        }
      LocationSearchUi.Empty ->
        contentRow("empty") { StatusText(stringResource(R.string.settings_location_not_found)) }
      LocationSearchUi.Error ->
        contentRow("error") {
          Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
            StatusText(
              stringResource(R.string.settings_location_error),
              modifier = Modifier.testTag(PlaceSheetTags.LOCATION_ERROR_TEXT),
            )
            // The reduced padding and the matching negative offset cancel out for the label,
            // while the button keeps its ripple and its full touch target.
            TextButton(
              onClick = { onEvent(SettingsEvent.SubmitLocationSearch) },
              modifier =
                Modifier.offset(x = -AppTheme.spacing.xs)
                  .heightIn(min = AppTheme.sizes.touchTarget)
                  .testTag(PlaceSheetTags.RETRY_LOCATION),
              contentPadding =
                PaddingValues(
                  horizontal = AppTheme.spacing.xs,
                  vertical = AppTheme.spacing.s,
                ),
            ) {
              Text(
                stringResource(R.string.settings_location_retry),
                modifier = Modifier.testTag(PlaceSheetTags.RETRY_LOCATION_LABEL),
              )
            }
          }
        }
    }
  }
}

/** The running request owns the row's trailing slot; a tap then does nothing. */
private fun currentLocationTrailing(search: LocationSearchUi): (@Composable () -> Unit)? =
  if (search == LocationSearchUi.CurrentLocationLoading) {
    { LoadingIndicator(modifier = Modifier.testTag(PlaceSheetTags.CURRENT_LOCATION_PROGRESS)) }
  } else null

private fun currentLocationClick(
  search: LocationSearchUi,
  onEvent: (SettingsEvent) -> Unit,
): (() -> Unit)? =
  if (search == LocationSearchUi.CurrentLocationLoading) null
  else ({ onEvent(SettingsEvent.UseCurrentLocation) })

/** Feedback for the button sits directly under its row, separate from geocoding search states. */
private fun IslandGroupScope.currentLocationFeedback(
  search: LocationSearchUi,
  onEvent: (SettingsEvent) -> Unit,
) {
  when (search) {
    LocationSearchUi.LocationOff ->
      contentRow("location-off") {
        Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
          StatusText(stringResource(R.string.settings_location_off))
          TextButton(
            onClick = { onEvent(SettingsEvent.TurnOnLocation) },
            modifier = Modifier.testTag(PlaceSheetTags.TURN_ON_LOCATION),
          ) {
            Text(stringResource(R.string.settings_location_turn_on))
          }
        }
      }
    LocationSearchUi.Unavailable ->
      contentRow("current-unavailable") {
        Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
          StatusText(stringResource(R.string.settings_location_unavailable))
          TextButton(
            onClick = { onEvent(SettingsEvent.UseCurrentLocation) },
            modifier = Modifier.testTag(PlaceSheetTags.RETRY_CURRENT_LOCATION),
          ) {
            Text(stringResource(R.string.settings_location_retry_current))
          }
        }
      }
    LocationSearchUi.Denied ->
      contentRow("denied") { StatusText(stringResource(R.string.settings_location_denied)) }
    else -> Unit
  }
}

/** Status copy uses the island's supporting-text style so it reads like the rows above it. */
@Composable
private fun StatusText(text: String, modifier: Modifier = Modifier) {
  Text(
    text = text,
    modifier = modifier,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
}

internal object PlaceSheetTags {
  const val NAME = "place-sheet-name"
  const val ADD_EQUIPMENT = "place-sheet-add-equipment"
  const val DELETE = "place-sheet-delete"
  const val USE_CURRENT = "place-sheet-use-current"
  const val PICK_ON_MAP = "place-sheet-pick-on-map"
  const val LOCATION_VALUE = "place-sheet-location-value"
  const val CLEAR_LOCATION = "place-sheet-clear-location"
  const val LOCATION_SEARCH = "place-sheet-location-search"
  const val LOCATION_PROGRESS = "place-sheet-location-progress"
  const val CURRENT_LOCATION_PROGRESS = "place-sheet-current-location-progress"
  const val TURN_ON_LOCATION = "place-sheet-turn-on-location"
  const val RETRY_CURRENT_LOCATION = "place-sheet-retry-current-location"
  const val RETRY_LOCATION = "place-sheet-retry-location"
  const val LOCATION_ERROR_TEXT = "place-sheet-location-error-text"
  const val RETRY_LOCATION_LABEL = "place-sheet-retry-location-label"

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

@Preview(name = "Place delete confirmation, light")
@Composable
private fun PlaceDeleteDialogLightPreview() =
  AppTheme(ThemeSettings(mode = ThemeMode.Light)) { PlaceDeleteDialog("Gym", {}, {}) }

@Preview(name = "Place delete confirmation, dark")
@Composable
private fun PlaceDeleteDialogDarkPreview() =
  AppTheme(ThemeSettings(mode = ThemeMode.Dark)) { PlaceDeleteDialog("Gym", {}, {}) }
