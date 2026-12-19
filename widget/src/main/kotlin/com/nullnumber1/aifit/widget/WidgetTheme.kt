package com.nullnumber1.aifit.widget

import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.glance.color.ColorProvider as DayNightColorProvider
import androidx.glance.color.ColorProviders as GlanceColorProviders
import androidx.glance.material3.ColorProviders as MaterialColorProviders
import androidx.glance.unit.ColorProvider
import com.nullnumber1.aifit.core.ui.theme.AppPalette
import com.nullnumber1.aifit.core.ui.theme.paletteColorScheme
import com.nullnumber1.aifit.core.ui.theme.withPureBlack

/**
 * Appearance the widget paints with. It mirrors the app's theme settings: the selected palette, the
 * dark mode and the pure black option; [dynamicColor] (wallpaper colors) takes precedence over the
 * palette, like in `AppTheme`.
 *
 * [dark] is null while the user keeps the system mode: the widget then carries both a day and a
 * night scheme, and the launcher resolves one of them itself when night mode changes.
 */
data class WidgetTheme(
  val palette: AppPalette = AppPalette.Classic,
  val dark: Boolean? = null,
  val pureBlack: Boolean = false,
  val dynamicColor: Boolean = false,
)

/** The schemes of one appearance; for an explicit mode only one side is present. */
internal data class WidgetColorSchemes(val light: ColorScheme?, val dark: ColorScheme?) {
  init {
    require(light != null || dark != null) { "At least one color scheme is required" }
  }

  /** Glance colors; system mode keeps both sides so a night mode switch needs no re-render. */
  fun glanceColors(): GlanceColorProviders =
    if (light != null && dark != null) {
      MaterialColorProviders(light, dark)
    } else {
      MaterialColorProviders(light ?: checkNotNull(dark))
    }

  /** Widget surface, a day and a night color in system mode. */
  fun background(): ColorProvider =
    if (light != null && dark != null) {
      DayNightColorProvider(day = light.surfaceContainerLowest, night = dark.surfaceContainerLowest)
    } else {
      ColorProvider((light ?: checkNotNull(dark)).surfaceContainerLowest)
    }
}

/** Resolves the stored appearance into the day and night schemes the widget paints. */
internal fun WidgetTheme.colorSchemes(context: Context): WidgetColorSchemes {
  fun scheme(dark: Boolean): ColorScheme {
    val base =
      if (dynamicColor) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
      } else {
        paletteColorScheme(palette, dark)
      }
    return if (dark && pureBlack) base.withPureBlack() else base
  }

  return when (dark) {
    true -> WidgetColorSchemes(light = null, dark = scheme(true))
    false -> WidgetColorSchemes(light = scheme(false), dark = null)
    null -> WidgetColorSchemes(light = scheme(false), dark = scheme(true))
  }
}
