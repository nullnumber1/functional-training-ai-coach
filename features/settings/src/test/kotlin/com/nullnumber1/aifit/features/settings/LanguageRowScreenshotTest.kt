package com.nullnumber1.aifit.features.settings

import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class LanguageRowScreenshotTest {
  @get:Rule val compose = createComposeRule()

  @Test fun fontScale1() = capture(1f, "language_row_font_scale_1")

  @Test fun fontScale2() = capture(2f, "language_row_font_scale_2")

  /** The row with its three choices is the language selection list. */
  private fun capture(scale: Float, name: String) {
    compose.setContent {
      val density = LocalDensity.current.density
      CompositionLocalProvider(LocalDensity provides Density(density, fontScale = scale)) {
        AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
          Surface { LanguageRow(AppLocaleUi.Russian, {}) }
        }
      }
    }
    compose.waitForIdle()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }
}
