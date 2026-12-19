package com.nullnumber1.aifit.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.ktx.animateColorScheme

/**
 * A seed color the scheme is built from. The seed always becomes `primary` with its full chroma;
 * [style] only tunes how MaterialKolor derives secondary and tertiary. Classic keeps TonalSpot so
 * existing snapshots stay unchanged, the other options use Vibrant/Expressive for livelier accents.
 */
enum class AppPalette(val seed: Color, val style: PaletteStyle) {
  Classic(Color(BRAND_SEED), PaletteStyle.TonalSpot),
  Ember(Color(BRAND_SEED), PaletteStyle.Vibrant),
  Ocean(Color(OCEAN_SEED), PaletteStyle.Vibrant),
  Teal(Color(TEAL_SEED), PaletteStyle.Vibrant),
  Forest(Color(FOREST_SEED), PaletteStyle.Vibrant),
  Violet(Color(VIOLET_SEED), PaletteStyle.Vibrant),
  Rose(Color(ROSE_SEED), PaletteStyle.Vibrant),
  Neon(Color(NEON_SEED), PaletteStyle.Expressive),
}

private const val BRAND_SEED = 0xFFE5481E
private const val OCEAN_SEED = 0xFF1E88E5
private const val TEAL_SEED = 0xFF00897B
private const val FOREST_SEED = 0xFF43A047
private const val VIOLET_SEED = 0xFF5E35B1
private const val ROSE_SEED = 0xFFD81B60
private const val NEON_SEED = 0xFF00E5FF

/** Scheme of one palette. Passing the seed as `seedColor` would mute primary to a beige. */
fun paletteColorScheme(
  palette: AppPalette,
  dark: Boolean,
  pureBlack: Boolean = false,
): ColorScheme {
  val scheme =
    dynamicColorScheme(
      primary = palette.seed,
      isDark = dark,
      style = palette.style,
      specVersion = ColorSpec.SpecVersion.SPEC_2025,
    )
  return if (dark && pureBlack) scheme.withPureBlack() else scheme
}

enum class ThemeMode {
  System,
  Light,
  Dark,
}

@Immutable
data class ThemeSettings(
  val mode: ThemeMode = ThemeMode.System,
  /** Black background and surfaces in dark mode; containers keep their tones. */
  val pureBlack: Boolean = false,
  /** Wallpaper-based colors (Material You) take precedence over the selected palette. */
  val dynamicColor: Boolean = false,
  val palette: AppPalette = AppPalette.Classic,
)

@Composable
fun AppTheme(settings: ThemeSettings = ThemeSettings(), content: @Composable () -> Unit) {
  val dark =
    when (settings.mode) {
      ThemeMode.System -> isSystemInDarkTheme()
      ThemeMode.Light -> false
      ThemeMode.Dark -> true
    }
  val context = LocalContext.current
  val target =
    remember(dark, settings.pureBlack, settings.dynamicColor, settings.palette) {
      if (settings.dynamicColor) {
        val wallpaper =
          if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        if (dark && settings.pureBlack) wallpaper.withPureBlack() else wallpaper
      } else {
        paletteColorScheme(settings.palette, dark, settings.pureBlack)
      }
    }
  // Palette and mode changes cross-fade instead of snapping (DESIGN.md, "Motion").
  val colors = animateColorScheme(target)
  MaterialExpressiveTheme(
    colorScheme = colors,
    typography = AppTypography,
    motionScheme = MotionScheme.expressive(),
    content = content,
  )
}

/** Turns the background surfaces black for the "pure black" mode; containers keep their tones. */
fun ColorScheme.withPureBlack(): ColorScheme =
  copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
  )

/**
 * Design tokens beyond MaterialTheme: `AppTheme.spacing.l`, `AppTheme.numerals.timerRing`. Tokens
 * are constants (no CompositionLocals): there is a single brand and density scaling is handled by
 * dp/sp.
 */
object AppTheme {
  val spacing: Spacing = Spacing()

  val sizes: Sizes = Sizes()

  val numerals: Numerals = Numerals()
}
