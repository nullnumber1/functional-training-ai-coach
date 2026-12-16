package com.nullnumber1.aifit.features.workout.run.vm

import android.app.Application
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.ui.testing.assertAllTextFromResources
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.run.ui.RUN_PLAN_SET_TAG
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The connected run screen on fakes: a strength block with logged sets and the set table. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WorkoutRunRouteScreenshotTest {

  @get:Rule val compose = createComposeRule()

  private val app: Application = ApplicationProvider.getApplicationContext()
  private val theme = mutableStateOf(ThemeSettings())

  @Test fun routeLight() = capture(ThemeMode.Light, "workout_run_route_light")

  @Test fun routeDark() = capture(ThemeMode.Dark, "workout_run_route_dark")

  @Test
  @Config(sdk = [35], qualifiers = "en-rXA-w411dp-h891dp-xxhdpi")
  fun `all visible texts come from resources`() {
    render(ThemeMode.Light, listOf(SetLog(RunVmFixtures.STRENGTH, 0, 0, 60.0, 5, null, true)))

    assertAllTextFromResources(
      compose,
      allow = { text ->
        // Synthetic plan title from RunVmFixtures: AI content, not app copy.
        text == "Synthetic run" ||
          // Exercise name from the catalog fixture, not a string resource.
          text == "Back squat"
      },
    )
  }

  @Test
  fun `run screen keeps the in-progress badge`() {
    render(ThemeMode.Light, listOf(SetLog(RunVmFixtures.STRENGTH, 0, 0, 60.0, 5, null, true)))

    compose
      .onNodeWithText(app.getString(R.string.run_in_progress), useUnmergedTree = true)
      .assertIsDisplayed()
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun routeLargeFontLight() = capture(ThemeMode.Light, "workout_run_route_large_font_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `ru route keeps adjacent logged rows`() = guardOnly(ThemeMode.Light, twoLoggedSets())

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `ru route keeps adjacent logged rows at double font scale`() =
    guardOnly(ThemeMode.Light, twoLoggedSets())

  private fun capture(mode: ThemeMode, name: String) {
    val setLogs = listOf(SetLog(RunVmFixtures.STRENGTH, 0, 0, 60.0, 5, null, true))
    render(mode, setLogs)
    // The reference keeps its original scroll position; only the guard scrolls the log into view.
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    assertPlanDisplayed()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.assertContrastGuardAcrossThemes(theme)
  }

  /** No reference is recorded: the Russian guard checks the plan list at both font scales. */
  private fun guardOnly(mode: ThemeMode, setLogs: List<SetLog>) {
    render(mode, setLogs)
    assertPlanDisplayed()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.assertContrastGuardAcrossThemes(theme)
  }

  private fun twoLoggedSets() =
    listOf(
      SetLog(RunVmFixtures.STRENGTH, 0, 0, 60.0, 5, null, true),
      SetLog(RunVmFixtures.STRENGTH, 0, 1, 62.5, 5, null, true),
    )

  private fun render(mode: ThemeMode, setLogs: List<SetLog>) {
    theme.value = ThemeSettings(mode = mode)
    val record =
      RunVmFixtures.record(completedBlocks = setOf(RunVmFixtures.WARMUP), setLogs = setLogs)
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
      AppTheme(theme.value) {
        Surface { WorkoutRunRoute(vm, onOpenSummary = {}, onBack = {}) }
      }
    }
    compose.waitForIdle()
  }

  /**
   * The guard skips nodes outside the viewport; the plan list sits at the bottom of a vertical
   * scroll. Scrolling to the planned set keeps it clear of the bottom bar.
   */
  private fun assertPlanDisplayed() {
    val set = compose.onAllNodesWithTag("$RUN_PLAN_SET_TAG:0:0", useUnmergedTree = true)
    set[0].performScrollTo()
    set[0].assertIsDisplayed()
  }
}
