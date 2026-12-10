package com.nullnumber1.aifit.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.nullnumber1.aifit.core.ui.component.heroGradient
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Text on a container must reach WCAG AA 4.5:1 with the container's own on-role (DESIGN.md, «Цвет и
 * контраст»), in light, dark and pure black brand schemes.
 */
class ContrastTest {

  @Test
  fun `every palette keeps text pairs readable in light and dark`() =
    AppPalette.entries.forEach { palette ->
      assertPairs(paletteColorScheme(palette, dark = false))
      assertPairs(paletteColorScheme(palette, dark = true))
    }

  @Test
  fun `pure black scheme text pairs reach 4_5`() =
    AppPalette.entries.forEach { palette ->
      assertPairs(paletteColorScheme(palette, dark = true, pureBlack = true))
    }

  @Test
  fun `every palette keeps run progress segments distinct`() =
    AppPalette.entries.forEach { palette ->
      assertSegments(paletteColorScheme(palette, dark = false))
      assertSegments(paletteColorScheme(palette, dark = true))
    }

  @Test
  fun `primary keeps the brand seed chroma`() {
    // The beige regression: TonalSpot with seedColor muted primary to a brick-beige. A saturated
    // primary has a clearly dominant red channel over blue.
    val light = paletteColorScheme(AppPalette.Classic, dark = false).primary
    assertTrue(light.red - light.blue > SATURATED_SPREAD, "primary is muted: $light")
  }

  private fun assertPairs(scheme: ColorScheme) {
    val failures =
      textPairs(scheme)
        .map { (name, pair) -> Triple(name, pair, contrast(pair.first, pair.second)) }
        .filter { (_, _, ratio) -> ratio < AA_TEXT }
        .map { (name, _, ratio) -> "$name %.2f".format(ratio) }
    assertTrue(failures.isEmpty(), "pairs below $AA_TEXT:1: $failures")
  }

  /**
   * The run screen's block progress (features:workout) draws done segments in the phase content
   * colour and upcoming ones as a [TRACK_ALPHA] track of it over the phase background.
   */
  private fun assertSegments(scheme: ColorScheme) {
    val failures =
      runPhases(scheme)
        .map { (name, phase) ->
          val (background, content) = phase
          val track = content.copy(alpha = TRACK_ALPHA).compositeOver(background)
          name to contrast(content, track)
        }
        .filter { (_, ratio) -> ratio < AA_GRAPHICS }
        .map { (name, ratio) -> "$name %.2f".format(ratio) }
    assertTrue(failures.isEmpty(), "done/upcoming segments below $AA_GRAPHICS:1: $failures")
  }

  /** Background and content roles of every run phase, as in features:workout `phaseColors`. */
  private fun runPhases(s: ColorScheme): Map<String, Pair<Color, Color>> =
    mapOf(
      "work" to (s.primaryContainer to s.onPrimaryContainer),
      "rest" to (s.tertiaryContainer to s.onTertiaryContainer),
      "countdown" to (s.surfaceContainerHighest to s.onSurface),
      "ready/finished" to (s.surface to s.onSurface),
    )

  private fun textPairs(s: ColorScheme): Map<String, Pair<Color, Color>> =
    mapOf(
      "onPrimary/primary" to (s.onPrimary to s.primary),
      "onSecondary/secondary" to (s.onSecondary to s.secondary),
      "onTertiary/tertiary" to (s.onTertiary to s.tertiary),
      "onPrimaryContainer/primaryContainer" to (s.onPrimaryContainer to s.primaryContainer),
      "onSecondaryContainer/secondaryContainer" to (s.onSecondaryContainer to s.secondaryContainer),
      "onTertiaryContainer/tertiaryContainer" to (s.onTertiaryContainer to s.tertiaryContainer),
      // Hero card: onPrimaryContainer text runs over both gradient stops.
      "hero start" to (s.onPrimaryContainer to heroGradient(s).first()),
      "hero end" to (s.onPrimaryContainer to heroGradient(s).last()),
      "onErrorContainer/errorContainer" to (s.onErrorContainer to s.errorContainer),
      "onSurface/surface" to (s.onSurface to s.surface),
      "onSurface/surfaceContainer" to (s.onSurface to s.surfaceContainer),
      "onSurface/surfaceContainerHigh" to (s.onSurface to s.surfaceContainerHigh),
      "onSurface/surfaceContainerHighest" to (s.onSurface to s.surfaceContainerHighest),
      // Locked block header tiles (#191) sit one step below the card's container role.
      "onSurface/surfaceContainerLowest" to (s.onSurface to s.surfaceContainerLowest),
      // Neutral StatusBadge (Completed in history).
      "onSurfaceVariant/surfaceContainerHighest" to
        (s.onSurfaceVariant to s.surfaceContainerHighest),
      "onSurfaceVariant/surface" to (s.onSurfaceVariant to s.surface),
      "onSurfaceVariant/surfaceContainer" to (s.onSurfaceVariant to s.surfaceContainer),
      "primary/surface" to (s.primary to s.surface),
      "primary/surfaceContainer" to (s.primary to s.surfaceContainer),
    )

  private fun contrast(a: Color, b: Color): Double {
    val la = a.luminance().toDouble()
    val lb = b.luminance().toDouble()
    return (max(la, lb) + FLARE) / (min(la, lb) + FLARE)
  }

  private companion object {
    const val AA_TEXT = 4.5
    const val AA_GRAPHICS = 3.0
    const val FLARE = 0.05
    const val SATURATED_SPREAD = 0.3f
  }
}
