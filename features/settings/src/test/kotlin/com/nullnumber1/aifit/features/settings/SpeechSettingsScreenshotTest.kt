package com.nullnumber1.aifit.features.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.speech.SpeechModel
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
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
class SpeechSettingsScreenshotTest {
  @get:Rule val compose = createComposeRule()
  private var state: SpeechModelUi by mutableStateOf(SpeechModelUi.Installing)
  private var confirm by mutableStateOf(false)

  @Test fun light() = captureAll(ThemeMode.Light, "light")

  @Test fun dark() = captureAll(ThemeMode.Dark, "dark")

  /** At font scale 2 the size badge wraps under the state word as a whole. */
  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun largeFont() {
    val archive = SpeechModel.GigaAmV4.totalBytes
    state = SpeechModelUi.Downloading(45_000_000L, archive)
    compose.setContent { AppTheme { Section() } }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertNoMidWordLineBreaks()
    compose.onRoot().captureRoboImage("src/test/screenshots/settings_speech_downloading_font_2.png")
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun narrowFontScaleTwo() = captureNarrow("settings_speech_failed_en_narrow_font_2")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun russianNarrowFontScaleTwo() = captureNarrow("settings_speech_failed_ru_narrow_font_2")

  private fun captureNarrow(name: String) {
    state = SpeechModelUi.Failed(SpeechFailureUi.Network, SpeechModel.GigaAmV4.totalBytes)
    confirm = false
    compose.setContent { AppTheme { Section() } }
    compose.waitForIdle()
    compose.assertNoMidWordLineBreaks(useUnmergedTree = true)
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }

  private fun captureAll(mode: ThemeMode, suffix: String) {
    val archive = SpeechModel.GigaAmV4.totalBytes
    val cases =
      listOf(
        "not_installed" to SpeechModelUi.NotInstalled(archive),
        "downloading" to SpeechModelUi.Downloading(45_000_000L, archive),
        "installing" to SpeechModelUi.Installing,
        "ready" to SpeechModelUi.Ready(248_000_000L),
        "failed_network" to SpeechModelUi.Failed(SpeechFailureUi.Network, archive),
        "delete_dialog" to SpeechModelUi.Ready(248_000_000L),
      )
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) { Section() }
    }
    cases.forEachIndexed { index, (name, ui) ->
      state = ui
      confirm = index == cases.lastIndex
      compose.waitForIdle()
      compose.assertScreenLayout()
      compose.onRoot().captureRoboImage("src/test/screenshots/settings_speech_${name}_$suffix.png")
    }
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun russianLight() = captureRussian("settings_speech_ru_light")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun russianLargeFontLight() = captureRussian("settings_speech_ru_large_font_light")

  private fun captureRussian(name: String) {
    val archive = SpeechModel.GigaAmV4.totalBytes
    state = SpeechModelUi.Downloading(45_000_000L, archive)
    confirm = false
    compose.setContent { AppTheme { Section() } }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }

  @Composable
  private fun Section() =
    SpeechSection(
      speech = state,
      onDownload = {},
      onCancel = {},
      onDelete = {},
      onConfirmDelete = {},
      onDismissDelete = {},
      confirmDelete = confirm,
    )
}
