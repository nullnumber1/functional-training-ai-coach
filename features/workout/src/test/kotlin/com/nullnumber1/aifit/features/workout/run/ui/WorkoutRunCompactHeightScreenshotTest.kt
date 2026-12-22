package com.nullnumber1.aifit.features.workout.run.ui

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

/**
 * Compact-height references of the Strength run screen: the Rest button and the running Rest bar
 * sit beside the Next block toolbar instead of stacking above it. Portrait split-screen and a short
 * landscape window are both covered in English and Russian at single and double font; full-height
 * portrait references are unchanged. The Rest button at double font in landscape uses a window of
 * 384 dp: at 411 dp the first exercise name lies in the scroll-edge fade, where its contrast is low
 * on purpose.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h450dp-xxhdpi")
class WorkoutRunCompactHeightScreenshotTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `strength block with rest button`() =
    capture("rest_button_en_1", sampleRunState(withTimer = false))

  @Test
  fun `strength block with rest timer running`() = capture("rest_timer_en_1", sampleRestState())

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h450dp-xxhdpi")
  fun `rest button in russian at single font`() =
    capture("rest_button_ru_1", sampleRunState(withTimer = false))

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h450dp-xxhdpi")
  fun `rest timer running in russian at single font`() =
    capture("rest_timer_ru_1", sampleRestState())

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h450dp-xxhdpi", fontScale = 2f)
  fun `rest button at double font`() =
    capture("rest_button_en_2", sampleRunState(withTimer = false))

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h450dp-xxhdpi", fontScale = 2f)
  fun `rest timer running at double font`() = capture("rest_timer_en_2", sampleRestState())

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h450dp-xxhdpi", fontScale = 2f)
  fun `rest button in russian at double font`() =
    capture("rest_button_ru_2", sampleRunState(withTimer = false))

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h450dp-xxhdpi", fontScale = 2f)
  fun `rest timer running in russian at double font`() =
    capture("rest_timer_ru_2", sampleRestState())

  @Test
  @Config(sdk = [35], qualifiers = "en-w891dp-h411dp-xxhdpi")
  fun `strength block with rest button in landscape`() =
    capture("rest_button_land_en_1", sampleRunState(withTimer = false))

  @Test
  @Config(sdk = [35], qualifiers = "en-w891dp-h411dp-xxhdpi")
  fun `strength block with rest timer running in landscape`() =
    capture("rest_timer_land_en_1", sampleRestState())

  @Test
  @Config(sdk = [35], qualifiers = "ru-w891dp-h411dp-xxhdpi")
  fun `rest button in russian in landscape`() =
    capture("rest_button_land_ru_1", sampleRunState(withTimer = false))

  @Test
  @Config(sdk = [35], qualifiers = "ru-w891dp-h411dp-xxhdpi")
  fun `rest timer running in russian in landscape`() =
    capture("rest_timer_land_ru_1", sampleRestState())

  @Test
  @Config(sdk = [35], qualifiers = "en-w891dp-h384dp-xxhdpi", fontScale = 2f)
  fun `rest button in landscape at double font`() =
    capture("rest_button_land_en_2", sampleRunState(withTimer = false))

  @Test
  @Config(sdk = [35], qualifiers = "en-w891dp-h411dp-xxhdpi", fontScale = 2f)
  fun `rest timer running in landscape at double font`() =
    capture("rest_timer_land_en_2", sampleRestState())

  @Test
  @Config(sdk = [35], qualifiers = "ru-w891dp-h384dp-xxhdpi", fontScale = 2f)
  fun `rest button in russian in landscape at double font`() =
    capture("rest_button_land_ru_2", sampleRunState(withTimer = false))

  @Test
  @Config(sdk = [35], qualifiers = "ru-w891dp-h411dp-xxhdpi", fontScale = 2f)
  fun `rest timer running in russian in landscape at double font`() =
    capture("rest_timer_land_ru_2", sampleRestState())

  private fun capture(name: String, state: RunUiState) {
    val settings = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))
    compose.setContent {
      AppTheme(settings.value) {
        WorkoutRunScreenContent(
          state,
          {},
          {},
          {},
          {},
          {},
          {},
          logContent = { RunPlanList(sampleBlock().items) },
        )
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/run_compact_${name}.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }
}
