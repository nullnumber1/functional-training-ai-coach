package com.nullnumber1.aifit.core.ui.testing

import androidx.compose.runtime.MutableState
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import com.nullnumber1.aifit.core.ui.theme.AppPalette
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings

/**
 * Theme settings that extend screen contrast coverage beyond the light and dark goldens. Pure black
 * turns the background and surfaces black while containers keep their tones; [VIBRANT_LIGHT] and
 * [VIBRANT_DARK] use one Vibrant seed palette so every container role is measured with derived
 * colours as well.
 */
object ContrastThemeVariants {
  val PURE_BLACK: ThemeSettings = ThemeSettings(mode = ThemeMode.Dark, pureBlack = true)
  val VIBRANT_LIGHT: ThemeSettings =
    ThemeSettings(mode = ThemeMode.Light, palette = AppPalette.Ember)
  val VIBRANT_DARK: ThemeSettings = ThemeSettings(mode = ThemeMode.Dark, palette = AppPalette.Ember)
  val ALL: List<ThemeSettings> = listOf(PURE_BLACK, VIBRANT_LIGHT, VIBRANT_DARK)

  fun describe(settings: ThemeSettings): String = buildString {
    append("mode=").append(settings.mode.name)
    if (settings.pureBlack) append(", pureBlack")
    if (settings.palette != AppPalette.Classic) append(", palette=").append(settings.palette.name)
  }
}

/**
 * Drives [settings] through every extended theme and runs [assertContrastGuard] on each rendered
 * state. The composition must read [settings] so the theme change reaches the pixels; the guard
 * reads those pixels directly, so no stored golden is needed. A failure names the theme, which
 * makes a finding attributable to pure black or to the Vibrant palette. The original value is
 * restored.
 */
fun ComposeContentTestRule.assertContrastGuardAcrossThemes(settings: MutableState<ThemeSettings>) {
  val original = settings.value
  try {
    ContrastThemeVariants.ALL.forEach { variant ->
      settings.value = variant
      waitForIdle()
      try {
        assertContrastGuard()
      } catch (failure: IllegalStateException) {
        throw IllegalStateException(
          "${ContrastThemeVariants.describe(variant)}: ${failure.message}",
          failure,
        )
      }
    }
  } finally {
    settings.value = original
    waitForIdle()
  }
}
