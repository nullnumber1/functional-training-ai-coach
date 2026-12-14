package com.nullnumber1.aifit.features.settings

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.Source
import com.nullnumber1.aifit.core.speech.SpeechModel
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.settings.sheet.ApiKeySheetContent
import com.nullnumber1.aifit.features.settings.sheet.PaletteSheetContent
import com.nullnumber1.aifit.features.settings.sheet.SourcesSheetContent
import com.nullnumber1.aifit.features.settings.sheet.TextValueSheetContent
import com.nullnumber1.aifit.features.settings.vm.SourcesUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Real Russian chrome references for the Settings audit surfaces at both font scales. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class SettingsAuditRussianScreenshotTest {

  @get:Rule val compose = createComposeRule()

  private var screen by mutableStateOf<@Composable () -> Unit>({})
  private val themeSettings = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun fontScale1() = captureAll(1f, 1)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun fontScale2() = captureAll(2f, 2)

  /** The narrow sheet is the case where the two localized actions have to stack. */
  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun apiKeyNarrow() {
    compose.setContent {
      AppTheme(themeSettings.value) {
        Surface { ApiKeySheetContent("synthetic-key", false, {}, {}, {}, {}) }
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.assertNoMidWordLineBreaks()
    compose
      .onRoot()
      .captureRoboImage("src/test/screenshots/settings_ru_api_key_both_narrow_font_2.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }

  /** Every other settings surface at the narrow double-font size keeps whole words. */
  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun narrowSurfacesHaveWholeWords() {
    compose.setContent {
      val density = LocalDensity.current.density
      CompositionLocalProvider(LocalDensity provides Density(density, 2f)) {
        AppTheme(themeSettings.value) { Surface { screen() } }
      }
    }
    surfaces().forEach { (_, content) ->
      screen = content
      compose.waitForIdle()
      compose.assertNoMidWordLineBreaks()
    }
  }

  private fun captureAll(scale: Float, suffix: Int) {
    compose.setContent {
      val density = LocalDensity.current.density
      CompositionLocalProvider(LocalDensity provides Density(density, scale)) {
        AppTheme(themeSettings.value) { Surface { screen() } }
      }
    }
    surfaces().forEach { (name, content) ->
      screen = content
      compose.waitForIdle()
      compose.assertScreenLayout()
      compose.assertContrastGuard()
      if (scale == 2f) compose.assertNoMidWordLineBreaks()
      compose
        .onRoot()
        .captureRoboImage("src/test/screenshots/settings_ru_${name}_font_${suffix}.png")
      compose.assertContrastGuardAcrossThemes(themeSettings)
    }
  }

  private fun surfaces() =
    listOf(
      "api_key_both" to
        @Composable {
          ApiKeySheetContent("synthetic-key", false, {}, {}, {}, {})
        },
      "text_value" to
        @Composable {
          TextValueSheetContent(
            stringResource(R.string.settings_base_url),
            "https://api.example.com/synthetic/path",
            {},
            {},
          )
        },
      "palette" to @Composable { PaletteSheetContent(PaletteUi.Ocean) {} },
      "sources" to
        @Composable {
          SourcesSheetContent(SourcesUiState.Ready(listOf(longRussianSource())), {}, {})
        },
      "import_replace" to @Composable { ImportReplaceDialog(AUDIT_URI, {}, {}) },
      "speech_delete" to
        @Composable {
          SpeechSection(
            SpeechModelUi.Ready(SpeechModel.GigaAmV4.totalBytes),
            {},
            {},
            {},
            {},
            {},
            confirmDelete = true,
          )
        },
      "language" to @Composable { LanguageRow(AppLocaleUi.Russian, {}) },
    )

  private fun longRussianSource() =
    Source(
      title = "Правила функционального мультифитнеса и базовые нормативы 2019 года",
      url = "https://example.invalid/ru/fm-2019-rules-and-standards",
      license = "Официальный документ, версия 2019 года",
    )

  private companion object {
    const val AUDIT_URI = "content://synthetic/backup"
  }
}
