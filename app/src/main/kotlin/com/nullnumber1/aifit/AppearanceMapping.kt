package com.nullnumber1.aifit

import com.nullnumber1.aifit.core.data.settings.AppearanceSettings
import com.nullnumber1.aifit.core.data.settings.PaletteSetting
import com.nullnumber1.aifit.core.data.settings.ThemeModeSetting
import com.nullnumber1.aifit.core.ui.theme.AppPalette
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.widget.WidgetTheme

/** Stored palette to the theme palette with the same seed and style. */
internal fun PaletteSetting.toAppPalette(): AppPalette =
  when (this) {
    PaletteSetting.Classic -> AppPalette.Classic
    PaletteSetting.Ember -> AppPalette.Ember
    PaletteSetting.Ocean -> AppPalette.Ocean
    PaletteSetting.Teal -> AppPalette.Teal
    PaletteSetting.Forest -> AppPalette.Forest
    PaletteSetting.Violet -> AppPalette.Violet
    PaletteSetting.Rose -> AppPalette.Rose
    PaletteSetting.Neon -> AppPalette.Neon
  }

/** Appearance preferences from DataStore drive the theme on every launch. */
internal fun AppearanceSettings.toThemeSettings(): ThemeSettings =
  ThemeSettings(
    mode =
      when (mode) {
        ThemeModeSetting.System -> ThemeMode.System
        ThemeModeSetting.Light -> ThemeMode.Light
        ThemeModeSetting.Dark -> ThemeMode.Dark
      },
    pureBlack = pureBlack,
    dynamicColor = dynamicColor,
    palette = palette.toAppPalette(),
  )

/**
 * Appearance of the home screen widget. [systemDark] is the device's night mode, used only while
 * the user keeps the system mode; an explicit light or dark mode wins over it.
 */
internal fun AppearanceSettings.toWidgetTheme(systemDark: Boolean): WidgetTheme =
  WidgetTheme(
    palette = palette.toAppPalette(),
    dark =
      when (mode) {
        ThemeModeSetting.System -> systemDark
        ThemeModeSetting.Light -> false
        ThemeModeSetting.Dark -> true
      },
    pureBlack = pureBlack,
    dynamicColor = dynamicColor,
  )
