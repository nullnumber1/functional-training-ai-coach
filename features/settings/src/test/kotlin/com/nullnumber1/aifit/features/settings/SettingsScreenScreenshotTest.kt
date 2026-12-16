package com.nullnumber1.aifit.features.settings

import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.testing.assertAllTextFromResources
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
@Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
class SettingsScreenScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test fun light() = capture(ThemeMode.Light, "settings_light")

  @Test fun dark() = capture(ThemeMode.Dark, "settings_dark")

  @Test
  @Config(sdk = [35], qualifiers = "en-rXA-w411dp-h1800dp-xxhdpi")
  fun `all visible texts come from resources`() {
    compose.setContent {
      AppTheme(ThemeSettings(mode = ThemeMode.Light)) { Surface { SettingsScreen() } }
    }
    compose.waitForIdle()

    assertAllTextFromResources(
      compose,
      allow = { text ->
        // Synthetic user content from previewSettingsUiState, not app copy.
        text == previewSettingsUiState.baseUrl ||
          text == previewSettingsUiState.model ||
          text == previewSettingsUiState.seedPreview ||
          // Language autonyms are resources marked translatable="false", so no pseudo markers.
          text == "English" ||
          text == "Русский"
      },
    )
  }

  private fun capture(mode: ThemeMode, name: String) {
    val settings = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent { AppTheme(settings.value) { Surface { SettingsScreen() } } }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }
}
