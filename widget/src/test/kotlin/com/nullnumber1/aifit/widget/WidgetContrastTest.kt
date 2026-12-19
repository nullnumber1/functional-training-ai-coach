package com.nullnumber1.aifit.widget

import androidx.compose.ui.graphics.Color
import com.nullnumber1.aifit.core.ui.testing.contrastRatio
import com.nullnumber1.aifit.core.ui.theme.AppPalette
import com.nullnumber1.aifit.core.ui.theme.paletteColorScheme
import kotlin.test.Test
import kotlin.test.assertTrue

/** Every text the widget paints keeps WCAG AA 4.5:1 with the surface it sits on. */
class WidgetContrastTest {

  @Test
  fun `widget text pairs keep 4_5 to 1 on every palette and mode`() {
    AppPalette.entries.forEach { palette ->
      listOf(false, true).forEach { dark ->
        listOf(false, true).forEach { pureBlack ->
          val scheme = paletteColorScheme(palette, dark, pureBlack)
          assertPair("title and details", scheme.onSurface, scheme.surfaceContainerLowest)
          assertPair("progress", scheme.primary, scheme.surfaceContainerLowest)
          assertPair("block chips", scheme.onSecondaryContainer, scheme.secondaryContainer)
          assertPair("action", scheme.onPrimary, scheme.primary)
        }
      }
    }
  }

  private fun assertPair(name: String, foreground: Color, background: Color) {
    val ratio = contrastRatio(foreground, background)
    assertTrue(ratio >= 4.5, "$name: %.2f on $background".format(ratio))
  }
}
