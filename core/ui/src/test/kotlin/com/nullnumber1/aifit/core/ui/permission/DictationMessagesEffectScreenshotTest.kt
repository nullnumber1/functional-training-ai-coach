package com.nullnumber1.aifit.core.ui.permission

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.R
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The permanent snackbar is a component golden; layout and contrast are checked on screens. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class DictationMessagesEffectScreenshotTest {
  @get:Rule val compose = createComposeRule()

  @Test fun light() = capture(ThemeMode.Light, "dictation_messages_effect_light")

  @Test fun dark() = capture(ThemeMode.Dark, "dictation_messages_effect_dark")

  private fun capture(mode: ThemeMode, name: String) {
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) {
        Surface(modifier = Modifier.fillMaxWidth()) {
          val openSettingsText = stringResource(R.string.dictation_open_settings)
          val hostState = remember { SnackbarHostState() }
          DictationMessagesEffect(flowOf("No microphone access"), hostState) { message ->
            dictationSnackbar(
              message = message,
              isPermanent = true,
              isDownloadFailed = false,
              openSettingsText = openSettingsText,
              onOpenSettings = {},
            )
          }
          SnackbarHost(hostState)
        }
      }
    }
    compose.waitForIdle()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }
}
