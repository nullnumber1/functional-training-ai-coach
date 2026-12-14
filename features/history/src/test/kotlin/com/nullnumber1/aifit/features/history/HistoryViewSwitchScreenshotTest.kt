package com.nullnumber1.aifit.features.history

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
class HistoryViewSwitchScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun workoutsWithCountLight() =
    capture(ThemeMode.Light, HistoryView.Workouts, 12, "history_view_switch_workouts_light")

  @Test
  fun workoutsWithCountDark() =
    capture(ThemeMode.Dark, HistoryView.Workouts, 12, "history_view_switch_workouts_dark")

  @Test
  fun progressLight() =
    capture(ThemeMode.Light, HistoryView.Progress, null, "history_view_switch_progress_light")

  @Test
  fun progressDark() =
    capture(ThemeMode.Dark, HistoryView.Progress, null, "history_view_switch_progress_dark")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun largeFontLight() =
    capture(ThemeMode.Light, HistoryView.Workouts, 12, "history_view_switch_large_font_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun russianLight() =
    capture(ThemeMode.Light, HistoryView.Workouts, 12, "history_view_switch_ru_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun russianDoubleFontLight() =
    capture(ThemeMode.Light, HistoryView.Workouts, 12, "history_view_switch_ru_large_font_light")

  private fun capture(mode: ThemeMode, selected: HistoryView, count: Int?, name: String) {
    val theme = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent {
      AppTheme(theme.value) { Surface { HistoryViewSwitch(selected, count, {}) } }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }
}
