package com.nullnumber1.aifit.core.ui.component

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
class SpeechModelDownloadDialogScreenshotTest {
  @get:Rule val compose = createComposeRule()
  private val themeSettings = mutableStateOf(ThemeSettings())

  @Test fun light() = capture(ThemeMode.Light, "speech_model_download_dialog_light")

  @Test fun dark() = capture(ThemeMode.Dark, "speech_model_download_dialog_dark")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun russianLight() {
    render(ThemeMode.Light)
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose
      .onRoot()
      .captureRoboImage("src/test/screenshots/speech_model_download_dialog_ru_font_1.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun russianDoubleFont() {
    render(ThemeMode.Light)
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose
      .onRoot()
      .captureRoboImage("src/test/screenshots/speech_model_download_dialog_ru_font_2.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }

  private fun capture(mode: ThemeMode, name: String) {
    render(mode)
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }

  private fun render(mode: ThemeMode) {
    themeSettings.value = ThemeSettings(mode = mode)
    compose.setContent {
      AppTheme(themeSettings.value) {
        Surface { SpeechModelDownloadDialog(ARCHIVE_BYTES, {}, {}) }
      }
    }
    compose.waitForIdle()
  }

  private companion object {
    const val ARCHIVE_BYTES = 247_400_177L
  }
}
