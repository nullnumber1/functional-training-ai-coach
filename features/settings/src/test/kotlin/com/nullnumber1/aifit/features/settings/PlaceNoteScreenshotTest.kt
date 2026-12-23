package com.nullnumber1.aifit.features.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.place.PlaceEditorTags
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.settings.sheet.PlaceSheetContent
import com.nullnumber1.aifit.features.settings.vm.PlaceDraft
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** High enough for the whole sheet at font scale 2. */
private const val EN = "en-w411dp-h2600dp-xxhdpi"
private const val RU = "ru-w411dp-h2600dp-xxhdpi"

private const val NOTE_EN = "One 24 kg kettlebell, low ceiling, no jumping after nine"
private const val NOTE_RU = "Одна гиря 24 кг, низкий потолок, после девяти не прыгать"

/** A filled note: the whole outline of the field is visible below its label (#701). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = EN)
class PlaceNoteScreenshotTest {
  @get:Rule val compose = createComposeRule()
  private val themeSettings = mutableStateOf(ThemeSettings())

  @Test
  @Config(qualifiers = EN, fontScale = 1f)
  fun noteEnFont1Light() = capture(ThemeMode.Light, NOTE_EN, "places_sheet_note_en_font_1_light")

  @Test
  @Config(qualifiers = EN, fontScale = 1f)
  fun noteEnFont1Dark() = capture(ThemeMode.Dark, NOTE_EN, "places_sheet_note_en_font_1_dark")

  @Test
  @Config(qualifiers = EN, fontScale = 2f)
  fun noteEnFont2Light() = capture(ThemeMode.Light, NOTE_EN, "places_sheet_note_en_font_2_light")

  @Test
  @Config(qualifiers = EN, fontScale = 2f)
  fun noteEnFont2Dark() = capture(ThemeMode.Dark, NOTE_EN, "places_sheet_note_en_font_2_dark")

  @Test
  @Config(qualifiers = RU, fontScale = 1f)
  fun noteRuFont1Light() = capture(ThemeMode.Light, NOTE_RU, "places_sheet_note_ru_font_1_light")

  @Test
  @Config(qualifiers = RU, fontScale = 1f)
  fun noteRuFont1Dark() = capture(ThemeMode.Dark, NOTE_RU, "places_sheet_note_ru_font_1_dark")

  @Test
  @Config(qualifiers = RU, fontScale = 2f)
  fun noteRuFont2Light() = capture(ThemeMode.Light, NOTE_RU, "places_sheet_note_ru_font_2_light")

  @Test
  @Config(qualifiers = RU, fontScale = 2f)
  fun noteRuFont2Dark() = capture(ThemeMode.Dark, NOTE_RU, "places_sheet_note_ru_font_2_dark")

  private fun capture(mode: ThemeMode, note: String, golden: String) {
    themeSettings.value = ThemeSettings(mode = mode)
    val draft =
      PlaceDraft(
        id = "gym",
        name = "Gym",
        type = PlaceType.Gym,
        weatherMatters = false,
        inventory = mapOf(EquipmentRef.BuiltIn(Equipment.Barbell) to EquipmentStatus.Available),
        inventoryNote = note,
      )
    compose.setContent {
      AppTheme(themeSettings.value) {
        Surface(Modifier.fillMaxSize()) {
          PlaceSheetContent(draft, canDelete = true, onEvent = {})
        }
      }
    }
    compose.waitForIdle()
    compose.onNodeWithTag(PlaceEditorTags.SAVE).assertIsDisplayed()
    compose.assertNoMidWordLineBreaks()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$golden.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }
}
