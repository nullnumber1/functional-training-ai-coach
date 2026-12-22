package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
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
class SpeechModelDownloadStatusScreenshotTest {
  @get:Rule val compose = createComposeRule()
  private val themeSettings = mutableStateOf(ThemeSettings())

  @Test fun light() = capture(ThemeMode.Light, "speech_model_download_status_light") { Running() }

  @Test fun dark() = capture(ThemeMode.Dark, "speech_model_download_status_dark") { Running() }

  @Test
  fun waitingLight() =
    capture(ThemeMode.Light, "speech_model_download_status_waiting_light") { Waiting() }

  @Test
  fun waitingDark() =
    capture(ThemeMode.Dark, "speech_model_download_status_waiting_dark") { Waiting() }

  @Composable
  private fun Waiting() {
    SpeechModelDownloadStatus(SpeechDownloadStatus.WaitingForConnection)
    SpeechModelDownloadStatus(SpeechDownloadStatus.WaitingForConnection, onCancel = {})
    SpeechModelWaitingText()
  }

  @Composable
  private fun Running() {
    SpeechModelDownloadStatus(SpeechDownloadStatus.Downloading(40_000_000L, 247_400_177L))
    SpeechModelDownloadStatus(SpeechDownloadStatus.Installing)
    SpeechModelDownloadStatus(
      status = SpeechDownloadStatus.Failed(SpeechDownloadFailure.Network),
      onRetry = {},
    )
  }

  private fun capture(mode: ThemeMode, name: String, content: @Composable () -> Unit) {
    themeSettings.value = ThemeSettings(mode = mode)
    compose.setContent {
      AppTheme(themeSettings.value) {
        Surface {
          Column(
            Modifier.padding(AppTheme.spacing.l),
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.l),
          ) {
            content()
          }
        }
      }
    }
    compose.waitForIdle()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }
}
