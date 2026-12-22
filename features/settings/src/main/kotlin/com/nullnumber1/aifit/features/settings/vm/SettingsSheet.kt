package com.nullnumber1.aifit.features.settings.vm

import com.nullnumber1.aifit.core.ai.geocoding.GeocodingMatch
import com.nullnumber1.aifit.core.data.location.CurrentLocationSource
import com.nullnumber1.aifit.core.data.settings.AiBaseUrlError
import com.nullnumber1.aifit.core.data.settings.validateAiBaseUrl
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.GeoPoint
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.features.settings.AppLocaleUi
import com.nullnumber1.aifit.features.settings.PaletteUi
import com.nullnumber1.aifit.features.settings.R
import com.nullnumber1.aifit.features.settings.ThemeModeUi
import com.nullnumber1.aifit.features.settings.map.MapCamera

/** The secondary choice currently open over the settings screen (F14). */
enum class SettingsSheet {
  BaseUrl,
  Model,
  Key,
  Budget,
  Seed,
  Place,
  Map,
  EquipmentPicker,
  Palette,
  Sources,
}

/** Every edit of the connected settings screen; drafts stay in the ViewModel across rotation. */
sealed interface SettingsEvent {
  data class Open(val sheet: SettingsSheet) : SettingsEvent

  data object Dismiss : SettingsEvent

  /** Loads the attribution register for the Sources sheet. */
  data object LoadSources : SettingsEvent

  data class BaseUrl(val value: String) : SettingsEvent

  data class Model(val value: String) : SettingsEvent

  data class Key(val value: String) : SettingsEvent

  data object ToggleKey : SettingsEvent

  data class Budget(val value: Int) : SettingsEvent

  data class Seed(val value: String) : SettingsEvent

  data object Save : SettingsEvent

  data object ClearKey : SettingsEvent

  data class Frequency(val value: Int) : SettingsEvent

  /** Localized built-in names supplied by the host for whole-pool search. */
  data class EquipmentLabels(val labels: Map<EquipmentRef, String>) : SettingsEvent

  /** Opens a new place draft; the id is allocated now, but nothing is stored until Save. */
  data object AddPlace : SettingsEvent

  data class OpenPlace(val id: String) : SettingsEvent

  /** Edits the draft only; the name is stored when the field loses focus or the sheet closes. */
  data class PlaceName(val value: String) : SettingsEvent

  /** The name field lost focus: an existing place stores the trimmed name unless it is blank. */
  data object PlaceNameDone : SettingsEvent

  data class PlaceTypeChanged(val value: PlaceType) : SettingsEvent

  data class WeatherMatters(val value: Boolean) : SettingsEvent

  data object SavePlace : SettingsEvent

  /** Opens the confirmation; only [DeletePlaceConfirm] writes to storage. */
  data object DeletePlace : SettingsEvent

  data object DeletePlaceConfirm : SettingsEvent

  /** Closes the confirmation without touching the place or its inventory. */
  data object DeletePlaceDismiss : SettingsEvent

  data class PlaceItemStatus(val ref: EquipmentRef, val status: EquipmentStatus) : SettingsEvent

  data class PlaceItemRemoved(val ref: EquipmentRef) : SettingsEvent

  /** Edits the free-text note of the place draft only. */
  data class PlaceInventoryNote(val value: String) : SettingsEvent

  /** The note field lost focus: an existing place stores the normalized note. */
  data object PlaceInventoryNoteDone : SettingsEvent

  /** The app went to the background: an existing place stores what is typed but not stored yet. */
  data object AppStopped : SettingsEvent

  /** The editor's tap; the Route owns the coarse permission request (F17). */
  data object UseCurrentLocation : SettingsEvent

  /** Dispatched by the Route after the permission check; the controller owns the request job. */
  data class CurrentLocation(val source: CurrentLocationSource) : SettingsEvent

  data object LocationPermissionDenied : SettingsEvent

  data class LocationQuery(val value: String) : SettingsEvent

  /** IME Search and Retry: send now, cancelling any pending debounce or running request. */
  data object SubmitLocationSearch : SettingsEvent

  data class PickLocation(val match: GeocodingMatch) : SettingsEvent

  data object ClearLocation : SettingsEvent

  /**
   * Opens the full-screen map editor. [source] is supplied only when coarse permission is already
   * granted, so the editor may try a short fix for a draft without a saved point.
   */
  data class OpenMap(val source: CurrentLocationSource? = null) : SettingsEvent

  /** Opens the system location settings from the explanation shown when location is off. */
  data object TurnOnLocation : SettingsEvent

  /** Cancel or system Back: the map closes without touching the location. */
  data object CloseMap : SettingsEvent

  /** Set location: the editor's camera target is stored through the usual rounded path. */
  data class SetMapLocation(val point: GeoPoint) : SettingsEvent

  /** Reports a pan or zoom so the controller owns the live camera across recompositions. */
  data class MapCameraMoved(val camera: MapCamera) : SettingsEvent

  data class OpenPicker(val target: PickerTarget) : SettingsEvent

  /** Returns from the picker to the place sheet, or closes it when opened from the row. */
  data object ClosePicker : SettingsEvent

  data class PickerQuery(val value: String) : SettingsEvent

  /** Adds the item to a place inventory, or toggles it in the carried set. */
  data class PickEquipment(val ref: EquipmentRef) : SettingsEvent

  /** Creates a custom pool item from the current query and picks it for the target. */
  data object AddCustomEquipment : SettingsEvent

  data class Theme(val mode: ThemeModeUi) : SettingsEvent

  data class PureBlack(val value: Boolean) : SettingsEvent

  data class DynamicColor(val value: Boolean) : SettingsEvent

  data class Palette(val value: PaletteUi) : SettingsEvent

  /** Writes straight to LocaleManager; no draft and no DataStore copy. */
  data class Language(val value: AppLocaleUi) : SettingsEvent

  /** Starts the download on the app scope; a second event while running does nothing. */
  data object SpeechDownload : SettingsEvent

  data object SpeechCancel : SettingsEvent

  /** Closes the missing-model dialog without starting a download. */
  data object SpeechDownloadDismiss : SettingsEvent

  /** Opens the delete confirmation; storage is touched only by [SpeechDeleteConfirm]. */
  data object SpeechDelete : SettingsEvent

  data object SpeechDeleteConfirm : SettingsEvent

  /** Closes only the delete dialog; sheet drafts stay untouched. */
  data object SpeechDeleteDismiss : SettingsEvent

  /** A SAF result: opens the replace confirmation, but reads no file and imports nothing. */
  data class ImportSelected(val uri: String) : SettingsEvent

  /** The only event allowed to read the selected file and replace stored data. */
  data object ImportConfirm : SettingsEvent

  /** Closes the confirmation without touching the file or the stored data. */
  data object ImportDismiss : SettingsEvent
}

/** Public form of the shared base URL check: the domain error cannot leak from the ViewModel. */
enum class BaseUrlErrorUi {
  Empty,
  NotHttps,
  Malformed,
}

internal fun validateBaseUrlUi(value: String): BaseUrlErrorUi? =
  when (validateAiBaseUrl(value)) {
    null -> null
    AiBaseUrlError.Empty -> BaseUrlErrorUi.Empty
    AiBaseUrlError.NotHttps -> BaseUrlErrorUi.NotHttps
    AiBaseUrlError.Malformed -> BaseUrlErrorUi.Malformed
  }

/** Binds the shared base URL check to the sheet's error strings. */
internal fun BaseUrlErrorUi.labelRes(): Int =
  when (this) {
    BaseUrlErrorUi.Empty -> R.string.settings_sheet_base_url_error_empty
    BaseUrlErrorUi.NotHttps -> R.string.settings_sheet_base_url_error_https
    BaseUrlErrorUi.Malformed -> R.string.settings_sheet_base_url_error_malformed
  }
