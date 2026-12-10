package com.nullnumber1.aifit.core.data.settings

/** Theme mode selected on the settings screen (F14). */
enum class ThemeModeSetting {
  System,
  Light,
  Dark,
}

/** Seed palette selected on the settings screen; names match the stored DataStore value. */
enum class PaletteSetting {
  Classic,
  Ember,
  Ocean,
  Teal,
  Forest,
  Violet,
  Rose,
  Neon,
}

/** Appearance preferences persisted in DataStore. */
data class AppearanceSettings(
  val mode: ThemeModeSetting = ThemeModeSetting.System,
  val pureBlack: Boolean = false,
  val dynamicColor: Boolean = false,
  val palette: PaletteSetting = PaletteSetting.Classic,
)
