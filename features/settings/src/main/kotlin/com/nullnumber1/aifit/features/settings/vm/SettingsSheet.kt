package com.nullnumber1.aifit.features.settings.vm

import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.features.settings.AppLocaleUi
import com.nullnumber1.aifit.features.settings.PaletteUi
import com.nullnumber1.aifit.features.settings.R
import com.nullnumber1.aifit.features.settings.ThemeModeUi
import com.nullnumber1.aifit.features.settings.sheet.BaseUrlError
import com.nullnumber1.aifit.features.settings.sheet.validateBaseUrl

/** The secondary choice currently open over the settings screen (F14). */
enum class SettingsSheet {
  BaseUrl,
  Model,
  Key,
  Budget,
  Seed,
  Equipment,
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

  data class EquipmentStatusChanged(val item: Equipment, val status: EquipmentStatus) :
    SettingsEvent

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

/** Public form of the #83 check: the internal validator type cannot leak from the ViewModel. */
enum class BaseUrlErrorUi {
  Empty,
  NotHttps,
  Malformed,
}

internal fun validateBaseUrlUi(value: String): BaseUrlErrorUi? =
  when (validateBaseUrl(value)) {
    null -> null
    BaseUrlError.Empty -> BaseUrlErrorUi.Empty
    BaseUrlError.NotHttps -> BaseUrlErrorUi.NotHttps
    BaseUrlError.Malformed -> BaseUrlErrorUi.Malformed
  }

/** Binds the pure base URL check from #83 to the sheet's error strings. */
internal fun BaseUrlErrorUi.labelRes(): Int =
  when (this) {
    BaseUrlErrorUi.Empty -> R.string.settings_sheet_base_url_error_empty
    BaseUrlErrorUi.NotHttps -> R.string.settings_sheet_base_url_error_https
    BaseUrlErrorUi.Malformed -> R.string.settings_sheet_base_url_error_malformed
  }
