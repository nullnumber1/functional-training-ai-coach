package com.nullnumber1.aifit.features.settings.sheet

import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.Source
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.settings.vm.SourcesUiState
import java.io.File
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SourcesSheetTest {

  @get:Rule val compose = createComposeRule()

  private val fixture = File("src/test/resources/catalog/i18n/sources.json")
  private val themeSettings = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))

  /** Parsed straight from the fixture: the settings feature has no catalog module dependency. */
  private fun sources(): List<Source> =
    Json.parseToJsonElement(fixture.readText()).jsonObject.values.map { entry ->
      val item = entry.jsonObject
      Source(
        title = item.getValue("title").jsonPrimitive.content,
        url = item.getValue("url").jsonPrimitive.content,
        license = item.getValue("license").jsonPrimitive.content,
      )
    }

  private fun setSheet(
    state: SourcesUiState = SourcesUiState.Ready(sources()),
    opened: MutableList<String> = mutableListOf(),
    retries: MutableList<Unit> = mutableListOf(),
  ) {
    themeSettings.value = ThemeSettings(mode = ThemeMode.Light)
    compose.setContent {
      AppTheme(themeSettings.value) {
        Surface {
          SourcesSheetContent(state, onOpen = { opened += it }, onRetry = { retries += Unit })
        }
      }
    }
  }

  @Test
  fun `every entry of the fixture is shown with title link and license`() {
    setSheet()

    sources().forEach { source ->
      compose.onNodeWithText(source.title).assertIsDisplayed()
      compose.onNodeWithText(source.url).assertIsDisplayed()
      compose.onNodeWithText(source.license).assertIsDisplayed()
    }
  }

  @Test
  fun `tapping a source opens its link`() {
    val opened = mutableListOf<String>()
    setSheet(opened = opened)

    compose.onNodeWithText(sources().first().title).performClick()

    assertEquals(listOf(sources().first().url), opened)
  }

  @Test
  fun `empty and error states are shown and error retries`() {
    val retries = mutableListOf<Unit>()
    val state = mutableStateOf<SourcesUiState>(SourcesUiState.Empty)
    themeSettings.value = ThemeSettings(mode = ThemeMode.Light)
    compose.setContent {
      AppTheme(themeSettings.value) {
        Surface {
          SourcesSheetContent(state.value, onOpen = {}, onRetry = { retries += Unit })
        }
      }
    }
    compose.onNodeWithText("No sources are bundled with this catalog").assertIsDisplayed()

    state.value = SourcesUiState.Error
    compose.waitForIdle()
    compose.onNodeWithText("The sources list could not be read. Try again.").assertIsDisplayed()
    compose.onNodeWithText("Retry").performClick()
    assertEquals(1, retries.size)
  }

  @Test
  fun light() {
    setSheet()
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/sources_sheet_light.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }

  @Test
  fun dark() {
    themeSettings.value = ThemeSettings(mode = ThemeMode.Dark)
    compose.setContent {
      AppTheme(themeSettings.value) {
        Surface { SourcesSheet(SourcesUiState.Ready(sources()), {}, {}) }
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/sources_sheet_dark.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun russianLight() = captureRussian("sources_sheet_ru_light")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun russianLargeFontLight() = captureRussian("sources_sheet_ru_large_font_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun narrowFontScaleTwoEnglish() = captureNarrow("sources_sheet_en_narrow_font_2", false)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun narrowFontScaleTwoRussian() = captureNarrow("sources_sheet_ru_narrow_font_2", true)

  private fun captureNarrow(name: String, russian: Boolean) {
    themeSettings.value = ThemeSettings(mode = ThemeMode.Light)
    compose.setContent {
      AppTheme(themeSettings.value) {
        Surface {
          SourcesSheetContent(SourcesUiState.Ready(listOf(longSource(russian))), {}, {})
        }
      }
    }
    compose.waitForIdle()
    compose.assertNoMidWordLineBreaks()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }

  private fun longSource(russian: Boolean) =
    if (russian) {
      longRussianSource()
    } else {
      Source(
        title = "Functional fitness standards and training rules for beginners 2026",
        url = "https://example.invalid/en/fm-2019-rules-and-standards-with-a-long-path",
        license = "Open document, version 2019",
      )
    }

  private fun captureRussian(name: String) {
    themeSettings.value = ThemeSettings(mode = ThemeMode.Light)
    compose.setContent {
      AppTheme(themeSettings.value) {
        Surface {
          SourcesSheetContent(
            SourcesUiState.Ready(listOf(longRussianSource())),
            onOpen = {},
            onRetry = {},
          )
        }
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }

  private fun longRussianSource() =
    Source(
      title = "Правила функционального мультифитнеса и базовые нормативы 2019 года",
      url = "https://example.invalid/ru/fm-2019-rules-and-standards",
      license = "Официальный документ, версия 2019 года",
    )
}
