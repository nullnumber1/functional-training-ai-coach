package com.nullnumber1.aifit.features.workout.run.vm

import android.app.Application
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.ui.testing.ExcludeFromScreenLayoutGuard
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The connected run screen on fakes: a strength block with one logged set and the set table. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
// Excluded from the screen layout guard: issue #132 covers the logged set row gap.
@ExcludeFromScreenLayoutGuard(issue = 132)
class WorkoutRunRouteScreenshotTest {

  @get:Rule val compose = createComposeRule()

  private val app: Application = ApplicationProvider.getApplicationContext()

  @Test fun routeLight() = capture(ThemeMode.Light, "workout_run_route_light")

  @Test fun routeDark() = capture(ThemeMode.Dark, "workout_run_route_dark")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun routeLargeFontLight() = capture(ThemeMode.Light, "workout_run_route_large_font_light")

  private fun capture(mode: ThemeMode, name: String) {
    val record =
      RunVmFixtures.record(
        completedBlocks = setOf(RunVmFixtures.WARMUP),
        setLogs = listOf(SetLog(RunVmFixtures.STRENGTH, 0, 0, 60.0, 5, null, true)),
      )
    val vm =
      WorkoutRunViewModel(
        RunVmFixtures.ID,
        FakeRunWorkouts(record),
        PreviewVmFixtures.catalog,
        FakeTimer(),
        SavedStateHandle(),
        app::getString,
        appScope = noOpAppScope,
      )
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) {
        Surface { WorkoutRunRoute(vm, onOpenSummary = {}, onBack = {}) }
      }
    }
    compose.waitForIdle()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }
}
