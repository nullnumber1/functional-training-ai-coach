package com.nullnumber1.aifit.features.onboarding

import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.component.SpeechDownloadStatus
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The seed step while the speech model waits for a connection. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class OnboardingSpeechWaitingScreenshotTest {
  @get:Rule val compose = createComposeRule()

  @Test fun waitingLight() = capture("onboarding_about_speech_waiting_light", ThemeMode.Light)

  @Test fun waitingDark() = capture("onboarding_about_speech_waiting_dark", ThemeMode.Dark)

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun waitingLargeFont() = capture("onboarding_about_speech_waiting_font_2", ThemeMode.Light)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun waitingRussian() = capture("onboarding_about_speech_waiting_ru", ThemeMode.Light)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun waitingRussianLargeFont() =
    capture("onboarding_about_speech_waiting_ru_font_2", ThemeMode.Light)

  private fun capture(name: String, mode: ThemeMode) {
    val theme = mutableStateOf(ThemeSettings(mode = mode))
    val state = OnboardingUiState(seed = "I train three times a week.", frequency = 2)
    compose.setContent {
      AppTheme(theme.value) {
        Surface {
          OnboardingContent(
            state = state,
            onEvent = {},
            onCheckConnection = {},
            onFinish = {},
            speechDownload = SpeechDownloadStatus.WaitingForConnection,
          )
        }
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertNoMidWordLineBreaks()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }
}
