package com.nullnumber1.aifit.widget

import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import com.nullnumber1.aifit.core.ui.theme.AppPalette
import com.nullnumber1.aifit.core.ui.theme.paletteColorScheme
import com.nullnumber1.aifit.core.ui.theme.withPureBlack

/**
 * Appearance the widget paints with. It mirrors the app's theme settings: the selected palette, the
 * resolved dark mode and the pure black option; [dynamicColor] (wallpaper colors) takes precedence
 * over the palette, like in `AppTheme`.
 */
data class WidgetTheme(
  val palette: AppPalette = AppPalette.Classic,
  val dark: Boolean = false,
  val pureBlack: Boolean = false,
  val dynamicColor: Boolean = false,
)

/** The Material scheme for this appearance, built the same way as in `AppTheme`. */
internal fun WidgetTheme.colorScheme(context: Context): ColorScheme {
  val scheme =
    if (dynamicColor) {
      if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
      paletteColorScheme(palette, dark)
    }
  return if (dark && pureBlack) scheme.withPureBlack() else scheme
}
