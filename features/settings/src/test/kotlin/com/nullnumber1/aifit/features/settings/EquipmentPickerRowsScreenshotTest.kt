package com.nullnumber1.aifit.features.settings

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.ui.R as CoreUiR
import com.nullnumber1.aifit.core.ui.place.PlaceEditorTags
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.settings.sheet.EquipmentPickerSheetContent
import com.nullnumber1.aifit.features.settings.vm.EquipmentItemUi
import com.nullnumber1.aifit.features.settings.vm.PickerTarget
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val EN = "en-w411dp-h891dp-xxhdpi"
private const val RU = "ru-w411dp-h891dp-xxhdpi"

private val addedItem = EquipmentRef.BuiltIn(Equipment.Dumbbell)
private val foundItem = EquipmentRef.BuiltIn(Equipment.Kettlebell)

/**
 * The rows under a search query: two results, one of them already in the place with the "added"
 * badge, and the custom row that is offered when nothing is found.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = EN)
class EquipmentPickerRowsScreenshotTest {
  @get:Rule val compose = createComposeRule()
  private val themeSettings = mutableStateOf(ThemeSettings())

  @Test
  @Config(qualifiers = EN, fontScale = 1f)
  fun resultsEnFont1Light() =
    captureResults(ThemeMode.Light, "bells", "equipment_picker_results_en_font_1_light")

  @Test
  @Config(qualifiers = EN, fontScale = 1f)
  fun resultsEnFont1Dark() =
    captureResults(ThemeMode.Dark, "bells", "equipment_picker_results_en_font_1_dark")

  @Test
  @Config(qualifiers = EN, fontScale = 2f)
  fun resultsEnFont2Light() =
    captureResults(ThemeMode.Light, "bells", "equipment_picker_results_en_font_2_light")

  @Test
  @Config(qualifiers = EN, fontScale = 2f)
  fun resultsEnFont2Dark() =
    captureResults(ThemeMode.Dark, "bells", "equipment_picker_results_en_font_2_dark")

  @Test
  @Config(qualifiers = RU, fontScale = 1f)
  fun resultsRuFont1Light() =
    captureResults(ThemeMode.Light, "Г", "equipment_picker_results_ru_font_1_light")

  @Test
  @Config(qualifiers = RU, fontScale = 1f)
  fun resultsRuFont1Dark() =
    captureResults(ThemeMode.Dark, "Г", "equipment_picker_results_ru_font_1_dark")

  @Test
  @Config(qualifiers = RU, fontScale = 2f)
  fun resultsRuFont2Light() =
    captureResults(ThemeMode.Light, "Г", "equipment_picker_results_ru_font_2_light")

  @Test
  @Config(qualifiers = RU, fontScale = 2f)
  fun resultsRuFont2Dark() =
    captureResults(ThemeMode.Dark, "Г", "equipment_picker_results_ru_font_2_dark")

  @Test
  @Config(qualifiers = EN, fontScale = 1f)
  fun customEnFont1Light() =
    captureCustom(
      ThemeMode.Light,
      "Barbell and dumbbell for strength training",
      "equipment_picker_custom_en_font_1_light",
    )

  @Test
  @Config(qualifiers = EN, fontScale = 1f)
  fun customEnFont1Dark() =
    captureCustom(
      ThemeMode.Dark,
      "Barbell and dumbbell for strength training",
      "equipment_picker_custom_en_font_1_dark",
    )

  @Test
  @Config(qualifiers = EN, fontScale = 2f)
  fun customEnFont2Dark() =
    captureCustom(
      ThemeMode.Dark,
      "Barbell and dumbbell for strength training",
      "equipment_picker_custom_en_font_2_dark",
    )

  @Test
  @Config(qualifiers = RU, fontScale = 1f)
  fun customRuFont1Dark() =
    captureCustom(
      ThemeMode.Dark,
      "Гантели и гири для силовых тренировок",
      "equipment_picker_ru_font_1_dark",
    )

  @Test
  @Config(qualifiers = RU, fontScale = 2f)
  fun customRuFont2Dark() =
    captureCustom(
      ThemeMode.Dark,
      "Гантели и гири для силовых тренировок",
      "equipment_picker_ru_font_2_dark",
    )

  private fun captureResults(mode: ThemeMode, query: String, golden: String) {
    render(mode, query, listOf(addedItem, foundItem).map { EquipmentItemUi(it) })
    val added =
      ApplicationProvider.getApplicationContext<Context>()
        .getString(CoreUiR.string.place_editor_added)
    // Exactly one row has the badge.
    compose.onNodeWithText(added, useUnmergedTree = true).assertExists()
    compose.onNodeWithTag(PlaceEditorTags.pickerItem(foundItem)).assertExists()
    capture(golden)
  }

  private fun captureCustom(mode: ThemeMode, query: String, golden: String) {
    render(mode, query, emptyList())
    capture(golden)
  }

  private fun render(mode: ThemeMode, query: String, results: List<EquipmentItemUi>) {
    themeSettings.value = ThemeSettings(mode = mode)
    compose.setContent {
      AppTheme(themeSettings.value) {
        Surface(Modifier.fillMaxSize()) {
          EquipmentPickerSheetContent(
            target = PickerTarget.Place("gym"),
            query = query,
            suggestions = emptyList(),
            results = results,
            selected = setOf(addedItem),
            onEvent = {},
          )
        }
      }
    }
    compose.waitForIdle()
  }

  private fun capture(golden: String) {
    compose.assertNoMidWordLineBreaks()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$golden.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }
}
