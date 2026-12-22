package com.nullnumber1.aifit.features.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.settings.sheet.EquipmentPickerSheet
import com.nullnumber1.aifit.features.settings.sheet.EquipmentPickerSheetContent
import com.nullnumber1.aifit.features.settings.sheet.PlaceSheet
import com.nullnumber1.aifit.features.settings.sheet.PlaceSheetContent
import com.nullnumber1.aifit.features.settings.vm.EquipmentItemUi
import com.nullnumber1.aifit.features.settings.vm.PickerTarget
import com.nullnumber1.aifit.features.settings.vm.PlaceDraft
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
class SettingsPlacesScreenshotTest {
  @get:Rule val compose = createComposeRule()
  private val themeSettings = mutableStateOf(ThemeSettings())

  @Test fun placeSheetLight() = capturePlace(ThemeMode.Light, 1f, "places_sheet_light")

  @Test fun placeSheetDark() = capturePlace(ThemeMode.Dark, 1f, "places_sheet_dark")

  @Test fun pickerLight() = capturePicker(ThemeMode.Light, 1f, "equipment_picker_light")

  @Test fun pickerDark() = capturePicker(ThemeMode.Dark, 1f, "equipment_picker_dark")

  @Test fun placeSheetFontScaleTwo() = capturePlace(ThemeMode.Light, 2f, "places_sheet_font_2")

  @Test
  fun placeSheetDarkFontScaleTwo() = capturePlace(ThemeMode.Dark, 2f, "places_sheet_font_2_dark")

  @Test fun pickerFontScaleTwo() = capturePicker(ThemeMode.Light, 2f, "equipment_picker_font_2")

  @Test
  fun pickerCarriedLight() =
    capturePicker(
      ThemeMode.Light,
      1f,
      "equipment_picker_carried_light",
      target = PickerTarget.Carried,
      placeName = null,
    )

  @Test
  fun pickerCarriedFontScaleTwo() =
    capturePicker(
      ThemeMode.Light,
      2f,
      "equipment_picker_carried_font_2",
      target = PickerTarget.Carried,
      placeName = null,
    )

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun placeSheetNarrowFontScaleTwo() =
    captureNarrowPlace(LONG_PLACE_NAME_EN, "places_sheet_en_narrow_font_2")

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun pickerNarrowFontScaleTwo() = captureNarrowPicker("equipment_picker_en_narrow_font_2")

  private fun captureNarrowPlace(name: String, golden: String) {
    compose.setContent {
      AppTheme(themeSettings.value) {
        Surface(Modifier.fillMaxSize()) {
          PlaceSheetContent(sampleDraft.copy(name = name), canDelete = true, onEvent = {})
        }
      }
    }
    compose.waitForIdle()
    compose.assertNoMidWordLineBreaks()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$golden.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }

  private fun captureNarrowPicker(golden: String) {
    compose.setContent {
      AppTheme(themeSettings.value) {
        Surface(Modifier.fillMaxSize()) {
          EquipmentPickerSheetContent(
            target = PickerTarget.Place("gym"),
            query = "Barbell and dumbbell for strength training",
            suggestions = sampleSuggestions,
            results = emptyList(),
            selected = emptySet(),
            onEvent = {},
            placeName = "Gym",
          )
        }
      }
    }
    compose.waitForIdle()
    compose.assertNoMidWordLineBreaks()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$golden.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }

  @Test
  fun mountedPlaceSheet() {
    compose.setContent {
      AppTheme(themeSettings.value) {
        PlaceSheet(sampleDraft, canDelete = true, showDelete = true, pool = emptyList(), {}, {})
      }
    }
    compose.waitForIdle()
  }

  @Test
  fun mountedPickerSheet() {
    compose.setContent {
      AppTheme(themeSettings.value) {
        EquipmentPickerSheet(
          target = PickerTarget.Carried,
          query = "",
          suggestions = sampleSuggestions,
          results = emptyList(),
          selected = emptySet(),
          onEvent = {},
          onDismiss = {},
        )
      }
    }
    compose.waitForIdle()
  }

  private fun capturePlace(mode: ThemeMode, scale: Float, name: String) {
    render(mode, scale) { PlaceSheetContent(sampleDraft, canDelete = true, onEvent = {}) }
    capture(name)
  }

  private fun capturePicker(
    mode: ThemeMode,
    scale: Float,
    name: String,
    target: PickerTarget = PickerTarget.Place("gym"),
    placeName: String? = "Gym",
  ) {
    render(mode, scale) {
      EquipmentPickerSheetContent(
        target = target,
        query = "",
        suggestions = sampleSuggestions,
        results = emptyList(),
        selected = emptySet(),
        onEvent = {},
        placeName = placeName,
      )
    }
    capture(name)
  }

  private fun render(mode: ThemeMode, scale: Float, content: @Composable () -> Unit) {
    themeSettings.value = ThemeSettings(mode = mode)
    compose.setContent {
      val density = LocalDensity.current.density
      CompositionLocalProvider(LocalDensity provides Density(density, fontScale = scale)) {
        AppTheme(themeSettings.value) { Surface(Modifier.fillMaxSize(), content = content) }
      }
    }
    compose.waitForIdle()
    if (scale == 2f) compose.assertNoMidWordLineBreaks()
  }

  private fun capture(name: String) {
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }
}

private const val LONG_PLACE_NAME_EN = "Fitness room with functional training zone and machines"
private const val LONG_PLACE_NAME_RU =
  "Спортивный зал с зоной функциональной подготовки и тренажерами"

private val sampleDraft =
  PlaceDraft(
    id = "gym",
    name = "Gym",
    type = PlaceType.Gym,
    weatherMatters = false,
    inventory =
      mapOf(
        EquipmentRef.BuiltIn(Equipment.Barbell) to EquipmentStatus.Available,
        EquipmentRef.BuiltIn(Equipment.Kettlebell) to EquipmentStatus.Unverified,
      ),
  )

private val sampleSuggestions =
  listOf(
    EquipmentItemUi(EquipmentRef.BuiltIn(Equipment.Barbell)),
    EquipmentItemUi(EquipmentRef.BuiltIn(Equipment.Dumbbell)),
    EquipmentItemUi(EquipmentRef.BuiltIn(Equipment.Kettlebell)),
    EquipmentItemUi(EquipmentRef.BuiltIn(Equipment.PullUpBar)),
    EquipmentItemUi(EquipmentRef.BuiltIn(Equipment.Rower)),
  )

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h1800dp-xxhdpi")
class SettingsPlacesRussianScreenshotTest {
  @get:Rule val compose = createComposeRule()
  private val themeSettings = mutableStateOf(ThemeSettings())

  @Test
  fun placeSheet() {
    compose.setContent {
      AppTheme(themeSettings.value) {
        Surface(Modifier.fillMaxSize()) { PlaceSheetContent(sampleDraft, true, {}) }
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/places_sheet_ru.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }

  @Test
  fun picker() {
    compose.setContent {
      AppTheme(themeSettings.value) {
        Surface(Modifier.fillMaxSize()) {
          EquipmentPickerSheetContent(
            target = PickerTarget.Carried,
            query = "",
            suggestions =
              listOf(
                EquipmentItemUi(EquipmentRef.BuiltIn(Equipment.Kettlebell)),
                EquipmentItemUi(EquipmentRef.BuiltIn(Equipment.Dumbbell)),
              ),
            results = emptyList(),
            selected = setOf(EquipmentRef.BuiltIn(Equipment.Kettlebell)),
            onEvent = {},
          )
        }
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/equipment_picker_ru.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }

  @Test
  fun pickerShowsCrossFitMachineNamesRu() {
    compose.setContent {
      AppTheme(themeSettings.value) {
        Surface(Modifier.fillMaxSize()) {
          EquipmentPickerSheetContent(
            target = PickerTarget.Place("ru-gym"),
            query = "",
            suggestions =
              listOf(
                EquipmentItemUi(EquipmentRef.BuiltIn(Equipment.AirBike)),
                EquipmentItemUi(EquipmentRef.BuiltIn(Equipment.AirRunner)),
                EquipmentItemUi(EquipmentRef.BuiltIn(Equipment.SkiErg)),
                EquipmentItemUi(EquipmentRef.BuiltIn(Equipment.Rower)),
              ),
            results = emptyList(),
            selected = emptySet(),
            onEvent = {},
            placeName = "Спортзал",
          )
        }
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/equipment_picker_machines_ru.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun placeSheetRussianFont1() = captureRussianPlace("places_sheet_ru_font_1")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun placeSheetRussianFont2() = captureRussianPlace("places_sheet_ru_font_2")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun placeSheetRussianFont1Dark() =
    captureRussianPlace("places_sheet_ru_font_1_dark", ThemeMode.Dark)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun placeSheetRussianFont2Dark() =
    captureRussianPlace("places_sheet_ru_font_2_dark", ThemeMode.Dark)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun pickerRussianFont1() = captureRussianPicker("equipment_picker_ru_font_1")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun pickerRussianFont2() = captureRussianPicker("equipment_picker_ru_font_2")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun pickerCarriedRussianFont2() =
    captureRussianPicker(
      "equipment_picker_carried_ru_font_2",
      target = PickerTarget.Carried,
      placeName = null,
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun placeSheetNarrowRussianFont2() = captureNarrowRussianPlace()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun pickerNarrowRussianFont2() = captureNarrowRussianPicker()

  private fun captureNarrowRussianPlace() {
    compose.setContent {
      AppTheme(themeSettings.value) {
        Surface(Modifier.fillMaxSize()) {
          PlaceSheetContent(
            sampleDraft.copy(name = LONG_PLACE_NAME_RU),
            canDelete = true,
            onEvent = {},
          )
        }
      }
    }
    compose.waitForIdle()
    compose.assertNoMidWordLineBreaks()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/places_sheet_ru_narrow_font_2.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }

  private fun captureNarrowRussianPicker() {
    compose.setContent {
      AppTheme(themeSettings.value) {
        Surface(Modifier.fillMaxSize()) {
          EquipmentPickerSheetContent(
            target = PickerTarget.Place("ru-gym"),
            query = "",
            suggestions = sampleSuggestions,
            results = emptyList(),
            selected = emptySet(),
            onEvent = {},
            placeName = "Спортзал",
          )
        }
      }
    }
    compose.waitForIdle()
    compose.assertNoMidWordLineBreaks()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/equipment_picker_ru_narrow_font_2.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }

  private fun captureRussianPlace(name: String, mode: ThemeMode = ThemeMode.Light) {
    themeSettings.value = ThemeSettings(mode = mode)
    compose.setContent {
      AppTheme(themeSettings.value) {
        Surface(Modifier.fillMaxSize()) {
          PlaceSheetContent(
            sampleDraft.copy(name = LONG_PLACE_NAME_RU),
            canDelete = true,
            onEvent = {},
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

  private fun captureRussianPicker(
    name: String,
    target: PickerTarget = PickerTarget.Place("ru-gym"),
    placeName: String? = "Спортзал",
  ) {
    compose.setContent {
      AppTheme(themeSettings.value) {
        Surface(Modifier.fillMaxSize()) {
          EquipmentPickerSheetContent(
            target = target,
            query = "Гантели и гири для силовых тренировок",
            suggestions = sampleSuggestions,
            results = emptyList(),
            selected = emptySet(),
            onEvent = {},
            placeName = placeName,
          )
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
}
