package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.workout.log.SetLogTable
import com.nullnumber1.aifit.features.workout.log.SetRowUi
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The run screen while resting: the table sits straight on the phase-tinted background, so the
 * headings, exercise names and segmented row groups are captured in both locales, themes and font
 * scales.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunRestLogScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test fun `rest log light`() = capture(ThemeMode.Light, englishRows(), "run_rest_log_en_light")

  @Test fun `rest log dark`() = capture(ThemeMode.Dark, englishRows(), "run_rest_log_en_dark")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `rest log large font light`() =
    capture(ThemeMode.Light, englishRows(), "run_rest_log_en_large_font_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `rest log large font dark`() =
    capture(ThemeMode.Dark, englishRows(), "run_rest_log_en_large_font_dark")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `rest log russian light`() = capture(ThemeMode.Light, russianRows(), "run_rest_log_ru_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `rest log russian dark`() = capture(ThemeMode.Dark, russianRows(), "run_rest_log_ru_dark")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `rest log russian large font light`() =
    capture(ThemeMode.Light, russianRows(), "run_rest_log_ru_large_font_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `rest log russian large font dark`() =
    capture(ThemeMode.Dark, russianRows(), "run_rest_log_ru_large_font_dark")

  private fun capture(mode: ThemeMode, rows: List<SetRowUi>, name: String) {
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) {
        WorkoutRunScreen(
          RunScreenState.Ready(sampleRestState()),
          {},
          {},
          {},
          {},
          {},
          {},
          {},
          logContent = { SetLogTable(rows, onTap = {}, onLongPress = {}) },
        )
      }
    }
    compose.waitForIdle()
    compose.assertNoMidWordLineBreaks(useUnmergedTree = true)
    compose.assertScreenLayout()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }

  private fun englishRows() =
    listOf(
      SetRowUi(0, 0, "Back squat", 60.0, 5, 60.0, 5, true),
      SetRowUi(0, 1, "Back squat", 60.0, 5, 62.5, 5, true),
      SetRowUi(0, 2, "Back squat", 60.0, 5, null, null, false),
      SetRowUi(1, 0, "Push-up", null, 12, null, 12, true),
      SetRowUi(1, 1, "Push-up", null, 12, null, null, false),
    )

  private fun russianRows() =
    listOf(
      SetRowUi(0, 0, "Приседания со штангой", 60.0, 5, 60.0, 5, true),
      SetRowUi(0, 1, "Приседания со штангой", 60.0, 5, 62.5, 5, true),
      SetRowUi(0, 2, "Приседания со штангой", 60.0, 5, null, null, false),
      SetRowUi(1, 0, "Отжимания", null, 12, null, 12, true),
      SetRowUi(1, 1, "Отжимания", null, 12, null, null, false),
    )
}
