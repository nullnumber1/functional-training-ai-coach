package com.nullnumber1.aifit.core.ui.component

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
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
class DictationButtonScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test fun idle() = capture(ThemeMode.Light, DictationButtonState.Idle, "dictation_button_idle")

  @Test
  fun recording() =
    capture(ThemeMode.Light, DictationButtonState.Recording, "dictation_button_recording")

  @Test fun busy() = capture(ThemeMode.Light, DictationButtonState.Busy, "dictation_button_busy")

  @Test
  fun idleDark() = capture(ThemeMode.Dark, DictationButtonState.Idle, "dictation_button_idle_dark")

  @Test
  fun recordingDark() =
    capture(ThemeMode.Dark, DictationButtonState.Recording, "dictation_button_recording_dark")

  @Test
  fun busyDark() = capture(ThemeMode.Dark, DictationButtonState.Busy, "dictation_button_busy_dark")

  private fun capture(mode: ThemeMode, state: DictationButtonState, name: String) {
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) { Surface { DictationButton(state, onClick = {}) } }
    }
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }
}
