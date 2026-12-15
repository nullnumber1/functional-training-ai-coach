package com.nullnumber1.aifit.features.settings

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.nullnumber1.aifit.core.ui.theme.AppPalette
import com.nullnumber1.aifit.core.ui.theme.paletteColorScheme
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Guards the destructive-import dialog's two buttons. Cancel uses the neutral `onSurfaceVariant`,
 * Replace is painted `error` through the shared destructive-confirmation button colors. Both sit on
 * the dialog's `surfaceContainerHigh` and must stay readable and distinguishable in Classic light
 * and dark (DESIGN.md, "Цвет и контраст"; issue #484).
 */
class ImportReplaceButtonContrastTest {

  @Test
  fun `both buttons reach AA contrast on the dialog surface`() {
    listOf(false, true).forEach { dark ->
      val scheme = paletteColorScheme(AppPalette.Classic, dark = dark)
      val surface = scheme.surfaceContainerHigh
      listOf("Cancel" to scheme.onSurfaceVariant, "Replace" to scheme.error).forEach {
        (name, content) ->
        val ratio = contrast(content, surface)
        assertTrue(
          ratio >= AA_TEXT,
          "$name on surfaceContainerHigh is %.2f:1 in ${if (dark) "dark" else "light"}"
            .format(ratio),
        )
      }
    }
  }

  @Test
  fun `dismiss and confirm are distinct tones in Classic`() {
    listOf(false, true).forEach { dark ->
      val scheme = paletteColorScheme(AppPalette.Classic, dark = dark)
      val delta = deltaE(scheme.onSurfaceVariant, scheme.error)
      assertTrue(
        delta >= MIN_DELTA_E,
        "Cancel and Replace are too close in ${if (dark) "dark" else "light"}: " +
          "deltaE %.1f".format(delta),
      )
    }
  }

  private fun contrast(a: Color, b: Color): Double {
    val la = a.luminance().toDouble()
    val lb = b.luminance().toDouble()
    return (max(la, lb) + FLARE) / (min(la, lb) + FLARE)
  }

  /** CIE76 distance in Lab: a simple, deterministic tone difference between the two roles. */
  private fun deltaE(a: Color, b: Color): Double {
    val (l1, a1, b1) = a.toLab()
    val (l2, a2, b2) = b.toLab()
    return sqrt((l1 - l2) * (l1 - l2) + (a1 - a2) * (a1 - a2) + (b1 - b2) * (b1 - b2))
  }

  private fun Color.toLab(): Triple<Double, Double, Double> {
    fun channel(value: Float): Double {
      val c = value.toDouble()
      return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }
    val r = channel(red)
    val g = channel(green)
    val bl = channel(blue)
    val x = (0.4124564 * r + 0.3575761 * g + 0.1804375 * bl) / 0.95047
    val y = 0.2126729 * r + 0.7151522 * g + 0.0721750 * bl
    val z = (0.0193339 * r + 0.1191920 * g + 0.9503041 * bl) / 1.08883
    fun f(t: Double) = if (t > 0.008856) t.pow(1.0 / 3.0) else 7.787 * t + 16.0 / 116.0
    val fx = f(x)
    val fy = f(y)
    val fz = f(z)
    return Triple(116.0 * fy - 16.0, 500.0 * (fx - fy), 200.0 * (fy - fz))
  }

  private companion object {
    const val AA_TEXT = 4.5
    const val MIN_DELTA_E = 25.0
    const val FLARE = 0.05
  }
}
