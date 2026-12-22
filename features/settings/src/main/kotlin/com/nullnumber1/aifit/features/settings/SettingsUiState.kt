package com.nullnumber1.aifit.features.settings

import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.speech.SpeechModel
import java.util.Locale

/** Immutable state of the settings screen (F14). Every edit is reported through a callback. */
data class SettingsUiState(
  val baseUrl: String,
  val model: String,
  val hasKey: Boolean,
  val tokenBudget: Int,
  val connection: ConnectionUi,
  val seedPreview: String,
  val frequency: Int?,
  val equipmentSummary: EquipmentSummary,
  val themeMode: ThemeModeUi,
  /** The per-app locale list; System means no app locales and follows the device language. */
  val appLocale: AppLocaleUi = AppLocaleUi.System,
  val pureBlack: Boolean,
  val dynamicColor: Boolean,
  val palette: PaletteUi,
  val busy: Boolean,
  val message: SettingsMessage?,
  val speech: SpeechModelUi = SpeechModelUi.NotInstalled(SpeechModel.GigaAmV4.totalBytes),
  /** SAF result awaiting the replace confirmation; the file is not read until it is confirmed. */
  val importConfirmationUri: String? = null,
  /** Places shown in the Places island, in stable repository order (F17). */
  val places: List<Place> = emptyList(),
  /** Number of portable items picked once and carried to any place (F17). */
  val carriedCount: Int = 0,
)

/** Speech-model state shown in settings; a local copy, never the `:core:speech` domain type. */
sealed interface SpeechModelUi {
  data class NotInstalled(val bytes: Long) : SpeechModelUi

  data object WaitingForConnection : SpeechModelUi

  data class Downloading(val downloadedBytes: Long, val totalBytes: Long) : SpeechModelUi

  data object Installing : SpeechModelUi

  data class Ready(val bytes: Long) : SpeechModelUi

  data class Failed(
    val reason: SpeechFailureUi,
    val bytes: Long,
    val bytesToFree: Long? = null,
  ) : SpeechModelUi
}

enum class SpeechFailureUi {
  Network,
  Checksum,
  Storage,
}

/** Whole megabytes for the settings row: 247 400 177 bytes reads as 247 MB. */
internal fun Long.toMegabytes(): Int = ((this + HALF_MEGABYTE) / BYTES_IN_MEGABYTE).toInt()

/**
 * Megabytes to free, rounded up and never zero: freeing the displayed amount must always satisfy
 * the download's space check. Unlike the size row, this figure is a lower bound, not an estimate.
 */
internal fun Long.toMegabytesCeiling(): Int =
  ((this - 1L) / BYTES_IN_MEGABYTE + 1L).toInt().coerceAtLeast(1)

private const val BYTES_IN_MEGABYTE = 1_000_000L
private const val HALF_MEGABYTE = BYTES_IN_MEGABYTE / 2

enum class ThemeModeUi {
  System,
  Light,
  Dark,
}

/** Choices of the Language row; the source of truth is the platform locale list. */
enum class AppLocaleUi {
  System,
  English,
  Russian;

  fun locales(): List<Locale> =
    when (this) {
      System -> emptyList()
      English -> listOf(Locale.ENGLISH)
      Russian -> listOf(Locale.forLanguageTag("ru"))
    }
}

/** Only an explicit app locale is a choice; an empty list always means System. */
internal fun List<Locale>.toAppLocaleUi(): AppLocaleUi =
  when (firstOrNull()?.language?.lowercase(Locale.ROOT)) {
    "en" -> AppLocaleUi.English
    "ru" -> AppLocaleUi.Russian
    else -> AppLocaleUi.System
  }

/** Palette options shown in the Appearance island; Dynamic uses wallpaper colors instead. */
enum class PaletteUi {
  Classic,
  Ember,
  Ocean,
  Teal,
  Forest,
  Violet,
  Rose,
  Neon,
  Dynamic,
}

enum class SettingsMessage {
  Exported,
  Imported,
  ImportUnsupportedVersion,
  ImportTooLarge,
  ImportActiveWorkout,
  ImportInvalid,
  ExportFailed,
  SaveFailed,
}

sealed interface ConnectionUi {
  data object Idle : ConnectionUi

  data object Checking : ConnectionUi

  data object Ok : ConnectionUi

  data class Failed(val kind: ConnectionFailureUi) : ConnectionUi
}

enum class ConnectionFailureUi {
  NotConfigured,
  Offline,
  Timeout,
  Unauthorized,
  RateLimited,
  Rejected,
  Server,
  InvalidAnswer,
}

/** Counts by EquipmentStatus shown in the Gym island. */
data class EquipmentSummary(
  val available: Int,
  val missing: Int,
  val unverified: Int,
)
