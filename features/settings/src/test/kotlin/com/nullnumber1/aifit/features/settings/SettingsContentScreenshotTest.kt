package com.nullnumber1.aifit.features.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.testing.ExcludeFromScreenLayoutGuard
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
// Excluded from the screen layout guard: issue #131 covers clipping of the long base URL and model
// labels.
@ExcludeFromScreenLayoutGuard(issue = 131)
class SettingsContentScreenshotTest {
  @get:Rule val compose = createComposeRule()

  // The sample state (key saved, connection Ok) is captured by SettingsScreenScreenshotTest.
  @Test fun notConfiguredLight() = capture(notConfigured, ThemeMode.Light, "not_configured_light")

  @Test fun notConfiguredDark() = capture(notConfigured, ThemeMode.Dark, "not_configured_dark")

  @Test
  fun previewPureBlack() {
    compose.setContent {
      AppTheme(ThemeSettings(mode = ThemeMode.Dark, pureBlack = true)) {
        ScreenshotContent(state = previewSettingsUiState)
      }
    }
    compose
      .onRoot()
      .captureRoboImage("src/test/screenshots/settings_content_preview_pure_black.png")
  }

  @Test fun busyWithMessageLight() = captureBusy(ThemeMode.Light, "busy_message_light")

  @Test fun busyWithMessageDark() = captureBusy(ThemeMode.Dark, "busy_message_dark")

  /** Every accessibility step gets a reference frame; long values fade instead of ellipsising. */
  @Test
  fun fontScaleSteps() {
    val scale = mutableStateOf(1f)
    compose.setContent {
      val density = LocalDensity.current.density
      CompositionLocalProvider(LocalDensity provides Density(density, fontScale = scale.value)) {
        AppTheme(ThemeSettings(mode = ThemeMode.Light)) { ScreenshotContent(state = longSeed) }
      }
    }
    listOf(1f, 1.15f, 1.3f, 1.5f, 1.8f, 2f).forEach { value ->
      scale.value = value
      compose.waitForIdle()
      val name = value.toString().replace('.', '_')
      compose
        .onRoot()
        .captureRoboImage("src/test/screenshots/settings_content_font_scale_$name.png")
    }
  }

  /** The host really clears the message, so the frame shows a state the app can reach. */
  private fun captureBusy(mode: ThemeMode, name: String) {
    val message = mutableStateOf<SettingsMessage?>(SettingsMessage.Exported)
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) {
        ScreenshotContent(
          state =
            previewSettingsUiState.copy(
              connection = ConnectionUi.Checking,
              busy = true,
              message = message.value,
            ),
          onMessageShown = { message.value = null },
        )
      }
    }
    compose.onRoot().captureRoboImage("src/test/screenshots/settings_content_$name.png")
  }

  private fun capture(state: SettingsUiState, mode: ThemeMode, name: String) {
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) { ScreenshotContent(state = state) }
    }
    compose.onRoot().captureRoboImage("src/test/screenshots/settings_content_$name.png")
  }
}

private const val GENERIC_SEED =
  "I want to build full-body strength and endurance. I have some strength training experience " +
    "and can use basic gym equipment. I can train three times a week."

private val longSeed =
  previewSettingsUiState.copy(
    baseUrl = "https://coach.example.com/api/v1/assistant/coach",
    model = "gemini-2-5-pro-preview-with-a-long-model-name",
    seedPreview = GENERIC_SEED,
  )

private val notConfigured =
  previewSettingsUiState.copy(
    baseUrl = "",
    model = "",
    hasKey = false,
    connection = ConnectionUi.Failed(ConnectionFailureUi.NotConfigured),
    seedPreview = "",
    frequency = null,
    themeMode = ThemeModeUi.Dark,
  )

@Composable
private fun ScreenshotContent(
  state: SettingsUiState,
  onMessageShown: () -> Unit = {},
) {
  Surface {
    SettingsContent(
      state,
      {},
      {},
      {},
      {},
      {},
      {},
      {},
      {},
      {},
      {},
      {},
      {},
      {},
      {},
      onMessageShown,
      Modifier.fillMaxSize(),
    )
  }
}
