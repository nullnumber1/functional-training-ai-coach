package com.nullnumber1.aifit.core.ui

import androidx.compose.material3.Surface
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.component.ErrorState
import com.nullnumber1.aifit.core.ui.testing.assertCenteredIconLabel
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ErrorStateScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test fun light() = capture(ThemeMode.Light, "error_state_light")

  @Test fun dark() = capture(ThemeMode.Dark, "error_state_dark")

  @Test
  @Config(qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `retry keeps its icon next to the label in Russian at double font`() {
    compose.setContent {
      AppTheme {
        Surface { ErrorState(title = "Не загрузилось", body = "Проверьте сеть.", onRetry = {}) }
      }
    }
    compose.waitForIdle()
    compose.assertCenteredIconLabel(compose.onNode(hasClickAction()))
    compose.assertLayoutInvariants(compose.onRoot())
  }

  private fun capture(mode: ThemeMode, name: String) {
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) {
        Surface {
          ErrorState(
            title = "Could not load",
            body = "Check your connection, then try again.",
            onRetry = {},
          )
        }
      }
    }
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }
}
