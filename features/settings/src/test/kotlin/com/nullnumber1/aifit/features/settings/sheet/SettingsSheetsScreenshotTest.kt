package com.nullnumber1.aifit.features.settings.sheet

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.label.labelRes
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
  fun `equipment rows skip bodyweight and apply a status immediately`() {
    val changes = mutableListOf<Pair<Equipment, EquipmentStatus>>()
    compose.setContent {
      AppTheme {
        Surface {
          EquipmentSheetContent(mapOf(Equipment.Barbell to EquipmentStatus.Available)) {
            equipment,
            status ->
            changes.add(equipment to status)
          }
        }
      }
    }
    assertEquals(
      0,
      compose.onAllNodesWithText(label(Equipment.Bodyweight.labelRes())).fetchSemanticsNodes().size,
    )
    compose.onAllNodesWithText(label(EquipmentStatus.Missing.labelRes()))[0].performClick()
    assertEquals(listOf(Equipment.Barbell to EquipmentStatus.Missing), changes)
  }

  @Test
  fun `the last equipment row scrolls into view and applies a status`() {
    val changes = mutableListOf<Pair<Equipment, EquipmentStatus>>()
    compose.setContent {
      AppTheme {
        Surface(Modifier.fillMaxSize()) {
          EquipmentSheetContent(emptyMap()) { equipment, status ->
            changes.add(equipment to status)
          }
        }
      }
    }
    val lastItem = Equipment.entries.last()
    val available = compose.onAllNodesWithText(label(EquipmentStatus.Available.labelRes()))
    val last = available[available.fetchSemanticsNodes().size - 1]
    last.performScrollTo().assertIsDisplayed().performClick()
    compose.onNodeWithText(label(lastItem.labelRes())).assertIsDisplayed()
    assertEquals(listOf(lastItem to EquipmentStatus.Available), changes)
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

  private fun captureAll(mode: ThemeMode, suffix: String) {
    compose.setContent { AppTheme(ThemeSettings(mode = mode)) { Surface { screen() } } }
    contents().forEach { (name, content) ->
      show(content)
      compose.onRoot().captureRoboImage("src/test/screenshots/settings_${name}_$suffix.png")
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
      "equipment" to @Composable { EquipmentSheetContent(emptyMap(), { _, _ -> }) },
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
      label(R.string.settings_sheet_equipment_title) to
        @Composable { EquipmentSheet(emptyMap(), { _, _ -> }, {}) },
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
