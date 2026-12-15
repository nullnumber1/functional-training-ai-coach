package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** References of the rest bar with its Skip control in both themes and both layouts. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RestBarScreenshotTest {
  @get:Rule val compose = createComposeRule()

  @Test fun `light regular`() = capture(ThemeMode.Light, compact = false, "rest_bar_light")

  @Test fun `dark regular`() = capture(ThemeMode.Dark, compact = false, "rest_bar_dark")

  @Test fun `light compact`() = capture(ThemeMode.Light, compact = true, "rest_bar_compact_light")

  @Test fun `dark compact`() = capture(ThemeMode.Dark, compact = true, "rest_bar_compact_dark")

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `english regular at double font`() = captureScreen("rest_bar_skip_en_regular_font2")

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h450dp-xxhdpi", fontScale = 2f)
  fun `english compact at double font`() = captureScreen("rest_bar_skip_en_compact_font2")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `russian regular at double font`() = captureScreen("rest_bar_skip_ru_regular_font2")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h450dp-xxhdpi", fontScale = 2f)
  fun `russian compact at double font`() = captureScreen("rest_bar_skip_ru_compact_font2")

  private fun capture(mode: ThemeMode, compact: Boolean, name: String) {
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) {
        Surface { RestBar(timer = sampleRestState().timer, visible = true, compact = compact) }
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }

  /** At double font the bar's width depends on the toolbar, so capture the whole run screen. */
  private fun captureScreen(name: String) {
    val settings = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))
    compose.setContent {
      AppTheme(settings.value) {
        WorkoutRunScreenContent(
          sampleRestState(),
          {},
          {},
          {},
          {},
          {},
          {},
        )
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }
}
