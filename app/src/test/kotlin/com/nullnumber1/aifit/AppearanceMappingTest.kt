package com.nullnumber1.aifit

import com.nullnumber1.aifit.core.data.settings.AppearanceSettings
import com.nullnumber1.aifit.core.data.settings.PaletteSetting
import com.nullnumber1.aifit.core.data.settings.ThemeModeSetting
import com.nullnumber1.aifit.core.ui.theme.AppPalette
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.widget.WidgetTheme
import kotlin.test.Test
import kotlin.test.assertEquals

/** Wiring from stored appearance to the theme: every mode and palette must map one to one. */
class AppearanceMappingTest {

  @Test
  fun `defaults map to the classic theme`() =
    assertEquals(ThemeSettings(), AppearanceSettings().toThemeSettings())

  @Test
  fun `every stored palette reaches its theme palette`() {
    PaletteSetting.entries.forEach { stored ->
      val actual = AppearanceSettings(palette = stored).toThemeSettings().palette
      assertEquals(expectedPalette(stored), actual)
    }
    assertEquals(
      AppPalette.entries.toSet(),
      PaletteSetting.entries.map(::expectedPalette).toSet(),
    )
  }

  @Test
  fun `every stored mode and palette reaches the theme`() {
    ThemeModeSetting.entries.forEach { storedMode ->
      PaletteSetting.entries.forEach { storedPalette ->
        val stored = AppearanceSettings(storedMode, true, true, storedPalette)
        assertEquals(
          ThemeSettings(
            expectedMode(storedMode),
            pureBlack = true,
            dynamicColor = true,
            palette = expectedPalette(storedPalette),
          ),
          stored.toThemeSettings(),
        )
      }
    }
  }

  @Test
  fun `widget theme resolves the system mode and keeps explicit modes`() {
    assertEquals(WidgetTheme(), AppearanceSettings().toWidgetTheme(systemDark = false))
    assertEquals(WidgetTheme(dark = true), AppearanceSettings().toWidgetTheme(systemDark = true))
    assertEquals(
      WidgetTheme(dark = false),
      AppearanceSettings(mode = ThemeModeSetting.Light).toWidgetTheme(systemDark = true),
    )
    assertEquals(
      WidgetTheme(
        palette = AppPalette.Ember,
        dark = true,
        pureBlack = true,
        dynamicColor = true,
      ),
      AppearanceSettings(
          mode = ThemeModeSetting.Dark,
          pureBlack = true,
          dynamicColor = true,
          palette = PaletteSetting.Ember,
        )
        .toWidgetTheme(systemDark = false),
    )
  }
}

/** Exhaustive on purpose: a new stored palette without a pair breaks this test's compilation. */
private fun expectedPalette(setting: PaletteSetting): AppPalette =
  when (setting) {
    PaletteSetting.Classic -> AppPalette.Classic
    PaletteSetting.Ember -> AppPalette.Ember
    PaletteSetting.Ocean -> AppPalette.Ocean
    PaletteSetting.Teal -> AppPalette.Teal
    PaletteSetting.Forest -> AppPalette.Forest
    PaletteSetting.Violet -> AppPalette.Violet
    PaletteSetting.Rose -> AppPalette.Rose
    PaletteSetting.Neon -> AppPalette.Neon
  }

private fun expectedMode(setting: ThemeModeSetting): ThemeMode =
  when (setting) {
    ThemeModeSetting.System -> ThemeMode.System
    ThemeModeSetting.Light -> ThemeMode.Light
    ThemeModeSetting.Dark -> ThemeMode.Dark
  }
