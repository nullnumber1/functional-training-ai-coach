package com.nullnumber1.aifit.features.settings

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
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

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ImportReplaceDialogScreenshotTest {
  @get:Rule val compose = createComposeRule()

  @Test fun light() = capture(ThemeMode.Light, "settings_import_replace_dialog_light")

  @Test fun dark() = capture(ThemeMode.Dark, "settings_import_replace_dialog_dark")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun lightFont2() {
    capture(ThemeMode.Light, "settings_import_replace_dialog_light_font_2")
    compose.assertNoMidWordLineBreaks()
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun darkFont2() {
    capture(ThemeMode.Dark, "settings_import_replace_dialog_dark_font_2")
    compose.assertNoMidWordLineBreaks()
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun russianLight() = capture(ThemeMode.Light, "settings_import_replace_dialog_ru_light")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun russianLargeFontLight() =
    capture(ThemeMode.Light, "settings_import_replace_dialog_ru_large_font_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun lightNarrowFont2() =
    captureNarrow(ThemeMode.Light, "settings_import_replace_dialog_en_narrow_font_2")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun russianNarrowFont2() =
    captureNarrow(ThemeMode.Light, "settings_import_replace_dialog_ru_narrow_font_2")

  private fun captureNarrow(mode: ThemeMode, name: String) {
    val settings = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent {
      AppTheme(settings.value) { ImportReplaceDialog(LONG_URI, {}, {}) }
    }
    compose.waitForIdle()
    compose.assertNoMidWordLineBreaks()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }

  private fun capture(mode: ThemeMode, name: String) {
    val settings = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent {
      AppTheme(settings.value) {
        ImportReplaceDialog("content://synthetic/backup", {}, {})
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }
}

/** The URI only gates the dialog; its own resource strings are the text these variants check. */
private const val LONG_URI = "content://com.synthetic.provider/backups/2026/12/settings-export.json"
