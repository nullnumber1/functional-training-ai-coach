package com.nullnumber1.aifit.features.workout.preview.vm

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

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WorkoutPreviewRouteScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test fun routeLight() = capture(ThemeMode.Light, "workout_preview_route_light")

  @Test fun routeDark() = capture(ThemeMode.Dark, "workout_preview_route_dark")

  private fun capture(mode: ThemeMode, name: String) {
    val settings = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent {
      AppTheme(settings.value) {
        Surface { WorkoutPreviewRoute(PreviewVmFixtures.viewModel(), {}, {}) }
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }
}
