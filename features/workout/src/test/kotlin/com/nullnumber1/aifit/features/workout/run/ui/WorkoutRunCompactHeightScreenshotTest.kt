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
 * landscape window are both covered; full-height portrait references are unchanged.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h450dp-xxhdpi")
class WorkoutRunCompactHeightScreenshotTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `strength block with rest button`() =
    capture("rest_button", sampleRunState(withTimer = false))

  @Test fun `strength block with rest timer running`() = capture("rest_timer", sampleRestState())

  @Test
  @Config(sdk = [35], qualifiers = "en-w891dp-h411dp-xxhdpi")
  fun `strength block with rest button in landscape`() =
    capture("rest_button_land", sampleRunState(withTimer = false))

  @Test
  @Config(sdk = [35], qualifiers = "en-w891dp-h411dp-xxhdpi")
  fun `strength block with rest timer running in landscape`() =
    capture("rest_timer_land", sampleRestState())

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
    compose.onRoot().captureRoboImage("src/test/screenshots/run_compact_${name}_en_1.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }
}
