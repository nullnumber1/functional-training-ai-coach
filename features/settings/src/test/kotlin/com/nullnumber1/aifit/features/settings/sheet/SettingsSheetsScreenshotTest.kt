package com.nullnumber1.aifit.features.settings.sheet

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.settings.PaletteUi
import com.nullnumber1.aifit.features.settings.R
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SettingsSheetsScreenshotTest {
  @get:Rule val compose = createComposeRule()

  private var screen by mutableStateOf<@Composable () -> Unit>({})

  @Test fun light() = captureAll(ThemeMode.Light, "light")

  @Test fun dark() = captureAll(ThemeMode.Dark, "dark")

  @Test
  fun `public sheets mount their content`() {
    compose.setContent { AppTheme { screen() } }
    mounted().forEach { (text, content) ->
      show(content)
      compose.onNodeWithText(text).assertIsDisplayed()
    }
  }

  @Test
  fun `text value requires a non-blank value and reports an error`() {
    var saves = 0
    compose.setContent {
      AppTheme {
        Surface {
          var value by remember { mutableStateOf("") }
          TextValueSheetContent(
            "Connection",
            value,
            { value = it },
            { saves++ },
            error = label(R.string.settings_sheet_base_url_error_https),
          )
        }
      }
    }
    compose.onNodeWithText(label(R.string.settings_sheet_base_url_error_https)).assertIsDisplayed()
    compose.onNodeWithText(label(R.string.settings_sheet_save)).assertIsNotEnabled()
    compose.onNode(hasSetTextAction()).performTextReplacement("https://api.example.com")
    compose.onNodeWithText(label(R.string.settings_sheet_save)).assertIsEnabled().performClick()
    assertEquals(1, saves)
  }

  @Test
  fun `api key toggles visibility, clears and saves`() {
    var toggles = 0
    var clears = 0
    var saves = 0
    compose.setContent {
      AppTheme {
        Surface {
          ApiKeySheetContent("synthetic-key", false, {}, { toggles++ }, { saves++ }, { clears++ })
        }
      }
    }
    compose.onNodeWithContentDescription(label(R.string.settings_sheet_api_key_show)).performClick()
    assertEquals(1, toggles)
    compose.onNodeWithText(label(R.string.settings_sheet_clear)).performClick()
    compose.onNodeWithText(label(R.string.settings_sheet_save)).performClick()
    assertEquals(1, clears)
    assertEquals(1, saves)
  }

  @Test
  fun `clear is hidden and save blocked when key is empty`() {
    compose.setContent {
      AppTheme { Surface { ApiKeySheetContent("", true, {}, {}, {}, null) } }
    }
    compose
      .onNodeWithContentDescription(label(R.string.settings_sheet_api_key_hide))
      .assertIsDisplayed()
    assertEquals(
      0,
      compose.onAllNodesWithText(label(R.string.settings_sheet_clear)).fetchSemanticsNodes().size,
    )
    compose.onNodeWithText(label(R.string.settings_sheet_save)).assertIsNotEnabled()
  }

  @Test
  fun `budget stepper sends clamped values and shows the count`() {
    val values = mutableListOf<Int>()
    val budget = label(R.string.settings_sheet_token_budget)
    compose.setContent {
      AppTheme { Surface { TokenBudgetSheetContent(MIN_TOKEN_BUDGET, { values.add(it) }, {}) } }
    }
    // Robolectric runs in en-US, so the count is grouped with a comma.
    compose.onNodeWithText("2,000").assertIsDisplayed()
    compose.onNodeWithText(tokens(MIN_TOKEN_BUDGET)).assertIsDisplayed()
    compose
      .onNodeWithContentDescription(label(R.string.settings_sheet_increase, budget))
      .performClick()
    compose
      .onNodeWithContentDescription(label(R.string.settings_sheet_decrease, budget))
      .performClick()
    assertEquals(listOf(MIN_TOKEN_BUDGET + TOKEN_BUDGET_STEP, MIN_TOKEN_BUDGET), values)
    compose.onAllNodes(hasText("−", substring = true)).assertCountEquals(0)
    compose.onAllNodes(hasText("+", substring = true)).assertCountEquals(0)
  }

  @Test
  fun `budget increase clamps at the maximum`() {
    val values = mutableListOf<Int>()
    val budget = label(R.string.settings_sheet_token_budget)
    compose.setContent {
      AppTheme { Surface { TokenBudgetSheetContent(MAX_TOKEN_BUDGET, { values.add(it) }, {}) } }
    }
    compose
      .onNodeWithContentDescription(label(R.string.settings_sheet_increase, budget))
      .performClick()
    assertEquals(listOf(MAX_TOKEN_BUDGET), values)
  }

  @Test
  fun `seed requires a non-blank value`() {
    var saves = 0
    compose.setContent {
      AppTheme {
        Surface {
          var value by remember { mutableStateOf("") }
          SeedSheetContent(value, { value = it }, { saves++ })
        }
      }
    }
    compose.onNodeWithText(label(R.string.settings_sheet_save)).assertIsNotEnabled()
    compose
      .onNodeWithText(label(R.string.settings_sheet_seed_label))
      .performTextReplacement("I train three times a week")
    compose.onNodeWithText(label(R.string.settings_sheet_save)).assertIsEnabled().performClick()
    assertEquals(1, saves)
  }

  @Test
  fun `palette sheet reports the chosen seed`() {
    val choices = mutableListOf<PaletteUi>()
    compose.setContent {
      AppTheme { Surface { PaletteSheetContent(PaletteUi.Classic) { choices.add(it) } } }
    }
    compose.onNodeWithText(label(R.string.settings_palette_ocean)).performClick()
    assertEquals(listOf(PaletteUi.Ocean), choices)
  }

  /** Every other settings sheet at the narrow double-font size keeps whole words. */
  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun narrowSheetsHaveWholeWords() {
    compose.setContent {
      val density = LocalDensity.current.density
      CompositionLocalProvider(LocalDensity provides Density(density, 2f)) {
        AppTheme { Surface { screen() } }
      }
    }
    contents().forEach { (_, content) ->
      show(content)
      compose.assertNoMidWordLineBreaks()
    }
  }

  private fun captureAll(mode: ThemeMode, suffix: String) {
    val settings = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent { AppTheme(settings.value) { Surface { screen() } } }
    contents().forEach { (name, content) ->
      show(content)
      compose.assertScreenLayout()
      compose.assertContrastGuard()
      compose.onRoot().captureRoboImage("src/test/screenshots/settings_${name}_$suffix.png")
      compose.assertContrastGuardAcrossThemes(settings)
    }
  }

  private fun contents() =
    listOf(
      "text_value" to @Composable { TextValueSheetContent("Model", "gpt-4o-mini", {}, {}) },
      "api_key" to @Composable { ApiKeySheetContent("synthetic-key", false, {}, {}, {}, null) },
      "token_budget" to @Composable { TokenBudgetSheetContent(16_000, {}, {}) },
      "seed" to @Composable { SeedSheetContent("I train three times a week.", {}, {}) },
      "seed_dictation_idle" to
        @Composable {
          SeedSheetContent(
            "I train three times a week.",
            {},
            {},
            dictationButton = DictationButtonState.Idle,
          )
        },
      "seed_dictation_recording" to
        @Composable {
          SeedSheetContent(
            "I train three times a week.",
            {},
            {},
            dictationButton = DictationButtonState.Recording,
          )
        },
      "seed_dictation_busy" to
        @Composable {
          SeedSheetContent(
            "I train three times a week.",
            {},
            {},
            dictationButton = DictationButtonState.Busy,
            modelDownloadMb = 45 to 167,
          )
        },
      "palette" to @Composable { PaletteSheetContent(PaletteUi.Ocean) {} },
    )

  private fun mounted() =
    listOf(
      "gpt-4o-mini" to @Composable { TextValueSheet("Model", "gpt-4o-mini", {}, {}, {}) },
      label(R.string.settings_sheet_api_key_stored) to
        @Composable { ApiKeySheet("synthetic-key", false, {}, {}, {}, null, {}) },
      label(R.string.settings_sheet_token_budget_title) to
        @Composable { TokenBudgetSheet(16_000, {}, {}, {}) },
      "I train three times a week." to
        @Composable { SeedSheet("I train three times a week.", {}, {}, {}) },
      label(R.string.settings_sheet_palette_title) to
        @Composable { PaletteSheet(PaletteUi.Classic, {}, {}) },
    )

  private fun show(content: @Composable () -> Unit) {
    screen = content
    compose.waitForIdle()
  }

  private fun tokens(value: Int): String =
    ApplicationProvider.getApplicationContext<Context>()
      .resources
      .getQuantityString(R.plurals.settings_sheet_tokens, value)

  private fun label(id: Int, vararg args: Any): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id, *args)
}
