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
class RollingTextScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test fun rollingTextLight() = capture(ThemeMode.Light, "rolling_text_light")

  @Test fun rollingTextDark() = capture(ThemeMode.Dark, "rolling_text_dark")

  private fun capture(mode: ThemeMode, name: String) {
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) {
        Surface { RollingText("45", AppTheme.numerals.timerRing) }
      }
    }
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }
}
