package com.nullnumber1.aifit.features.settings.sheet

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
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
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Save of every settings sheet carries the check icon, and shares its row with Clear. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SaveButtonIconTest {

  @get:Rule val compose = createComposeRule()

  private val settings = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))
  private var screen by mutableStateOf<@Composable () -> Unit>({})

  @Test
  fun `base url save has an icon`() = checkIcon { value ->
    TextValueSheetContent("Base URL", value, {}, {})
  }

  @Test
  fun `model save has an icon`() = checkIcon { value ->
    TextValueSheetContent("Model", value, {}, {})
  }

  @Test
  fun `api key save has an icon`() = checkIcon { value ->
    ApiKeySheetContent(value, false, {}, {}, {}, {})
  }

  @Test fun `about you save has an icon`() = checkIcon { value -> SeedSheetContent(value, {}, {}) }

  /** The stepper always holds a valid number, so this Save has no disabled state. */
  @Test
  fun `context budget save has an icon`() {
    render()
    show { TokenBudgetSheetContent(MIN_TOKEN_BUDGET, {}, {}) }
    compose.onNodeWithTag(SettingsSheetTags.SAVE).assertIsEnabled()
    assertSaveHasIcon()
  }

  @Test
  fun `api key actions share a row in English`() {
    render()
    show { ApiKeyWithClear() }
    assertEquals(bounds(SettingsSheetTags.CLEAR).top, bounds(SettingsSheetTags.SAVE).top, 1f)
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `api key actions share a row in Russian`() {
    render()
    show { ApiKeyWithClear() }
    assertEquals(bounds(SettingsSheetTags.CLEAR).top, bounds(SettingsSheetTags.SAVE).top, 1f)
  }

  // Between the scales where both labels fit half a row and where they clearly do not, equal halves
  // can be narrower than the longer label: the words must stay whole at every step.
  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1.5f)
  fun `api key labels stay whole at font scale 1_5`() = checkWholeWords()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1.75f)
  fun `api key labels stay whole at font scale 1_75`() = checkWholeWords()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `api key labels stay whole at font scale 2`() = checkWholeWords()

  @Test
  @Config(qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `api key labels stay whole in a narrow window`() = checkWholeWords()

  @Test fun sheetsEnFont1() = capture("en_font_1")

  @Test @Config(fontScale = 2f) fun sheetsEnFont2() = capture("en_font_2")

  @Test @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi") fun sheetsRuFont1() = capture("ru_font_1")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun sheetsRuFont2() = capture("ru_font_2")

  private fun checkIcon(content: @Composable (String) -> Unit) {
    render()
    show { content("synthetic") }
    compose.onNodeWithTag(SettingsSheetTags.SAVE).assertIsEnabled()
    assertSaveHasIcon()
    show { content("") }
    compose.onNodeWithTag(SettingsSheetTags.SAVE).assertIsNotEnabled()
    assertSaveHasIcon()
  }

  private fun assertSaveHasIcon() {
    compose
      .onNodeWithTag(SettingsSheetTags.SAVE, useUnmergedTree = true)
      .assert(hasAnyDescendant(hasTestTag(SAVE_ICON_TAG)))
  }

  private fun checkWholeWords() {
    render()
    show { ApiKeyWithClear() }
    compose.assertNoMidWordLineBreaks()
  }

  private fun capture(suffix: String) {
    render()
    val sheets =
      listOf(
        "text_value" to @Composable { TextValueSheetContent("Model", "gpt-4o-mini", {}, {}) },
        "api_key_clear" to @Composable { ApiKeyWithClear() },
      )
    sheets.forEach { (name, content) ->
      show(content)
      listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark).forEach { (theme, mode) ->
        settings.value = ThemeSettings(mode = mode)
        compose.waitForIdle()
        compose.assertScreenLayout()
        compose.assertContrastGuard()
        compose.assertNoMidWordLineBreaks()
        compose
          .onRoot()
          .captureRoboImage("src/test/screenshots/settings_${name}_${suffix}_$theme.png")
      }
      compose.assertContrastGuardAcrossThemes(settings)
    }
  }

  @Composable
  private fun ApiKeyWithClear() {
    ApiKeySheetContent("synthetic-key", false, {}, {}, {}, {})
  }

  private fun render() {
    compose.setContent { AppTheme(settings.value) { Surface { screen() } } }
  }

  private fun show(content: @Composable () -> Unit) {
    screen = content
    compose.waitForIdle()
  }

  private fun bounds(tag: String): Rect =
    compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

  private companion object {
    const val SAVE_ICON_TAG = "settings-save-icon"
  }
}
