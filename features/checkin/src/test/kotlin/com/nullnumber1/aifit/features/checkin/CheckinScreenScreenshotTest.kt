package com.nullnumber1.aifit.features.checkin

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.data.inventory.DefaultInventory
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.history.BodyArea
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class CheckinScreenScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test fun emptyLight() = capture(ThemeMode.Light, filled = false, "checkin_empty_light")

  @Test fun emptyDark() = capture(ThemeMode.Dark, filled = false, "checkin_empty_dark")

  @Test
  fun emptyPureBlack() =
    capture(
      ThemeSettings(mode = ThemeMode.Dark, pureBlack = true),
      filled = false,
      "checkin_empty_pure_black",
    )

  @Test fun filledLight() = capture(ThemeMode.Light, filled = true, "checkin_filled_light")

  @Test fun filledDark() = capture(ThemeMode.Dark, filled = true, "checkin_filled_dark")

  @Test
  fun filledPureBlack() =
    capture(
      ThemeSettings(mode = ThemeMode.Dark, pureBlack = true),
      filled = true,
      "checkin_filled_pure_black",
    )

  @Test
  @Config(fontScale = 1.5f)
  fun filledLargeFontLight() =
    capture(ThemeMode.Light, filled = true, "checkin_filled_large_font_light")

  @Test
  @Config(fontScale = 2f)
  fun filledDoubleFontLight() =
    capture(ThemeMode.Light, filled = true, "checkin_filled_double_font_light")

  @Test
  @Config(fontScale = 2f)
  fun emptyDoubleFontLight() =
    capture(ThemeMode.Light, filled = false, "checkin_empty_double_font_light")

  @Test
  @Config(fontScale = 2f)
  fun partnerSelectedDoubleFontLight() {
    val theme = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))
    compose.setContent {
      AppTheme(theme.value) {
        CheckinScreen(
          state =
            CheckinUiState(
              minutes = CheckinUiState.LONG_MINUTES,
              energy = 4,
              soreAreas = setOf(BodyArea.LowerBack, BodyArea.Neck),
              note = "Rack is busy",
              withPartner = true,
            ),
          onMinutes = {},
          onEnergy = {},
          onToggleArea = {},
          onNote = {},
          onGenerate = {},
          onTogglePartner = {},
        )
      }
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/checkin_partner_double_font_light.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun filledRussian() = capture(ThemeMode.Light, filled = true, "checkin_filled_ru_font_1")

  @Test
  @Config(fontScale = 2f)
  fun filledDoubleFontDark() =
    capture(ThemeMode.Dark, filled = true, "checkin_filled_double_font_dark")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun filledRussianDark() = capture(ThemeMode.Dark, filled = true, "checkin_filled_ru_font_1_dark")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun filledRussianLargeFontDark() =
    capture(ThemeMode.Dark, filled = true, "checkin_filled_ru_font_2_dark")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun filledRussianLargeFont() {
    capture(ThemeMode.Light, filled = true, "checkin_filled_ru_font_2")
    listOf(
        R.string.checkin_area_shoulders,
        R.string.checkin_area_elbows,
        R.string.checkin_area_wrists,
        R.string.checkin_area_upper_back,
        R.string.checkin_area_lower_back,
        R.string.checkin_area_hips,
        R.string.checkin_area_knees,
        R.string.checkin_area_ankles,
        R.string.checkin_area_neck,
        R.string.checkin_generate,
      )
      .forEach { assertWithinScreen(label(it)) }

    val generate =
      compose
        .onNodeWithText(label(R.string.checkin_generate), useUnmergedTree = true)
        .fetchSemanticsNode()
    val action = checkNotNull(generate.config[SemanticsActions.GetTextLayoutResult])
    val layouts = mutableListOf<TextLayoutResult>()
    assertTrue(checkNotNull(action.action)(layouts))
    val layout = layouts.single()
    assertFalse("generate label is clipped vertically", layout.didOverflowHeight)
    assertFalse("generate label is clipped horizontally", layout.hasVisualOverflow)
  }

  @Test
  fun dictationIdle() =
    capture(ThemeMode.Light, filled = true, "checkin_dictation_idle", DictationButtonState.Idle)

  @Test
  fun placesAndCarriedLight() =
    capturePlaces(ThemeSettings(mode = ThemeMode.Light), "checkin_places_light")

  @Test
  fun placesAndCarriedDark() =
    capturePlaces(ThemeSettings(mode = ThemeMode.Dark), "checkin_places_dark")

  @Test
  fun placesAndCarriedPureBlack() =
    capturePlaces(
      ThemeSettings(mode = ThemeMode.Dark, pureBlack = true),
      "checkin_places_pure_black",
    )

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun placesAndCarriedRussian() =
    capturePlaces(ThemeSettings(mode = ThemeMode.Light), "checkin_places_ru_font_1")

  @Test
  fun singlePlaceEnglish() =
    capturePlaceChoice(
      places = listOf(ONE_PLACE),
      name = "checkin_place_one_en_font_1",
    )

  @Test
  @Config(fontScale = 2f)
  fun singlePlaceEnglishDoubleFont() =
    capturePlaceChoice(
      places = listOf(ONE_PLACE),
      name = "checkin_place_one_en_font_2",
    )

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun singlePlaceRussian() =
    capturePlaceChoice(
      places = listOf(ONE_PLACE),
      name = "checkin_place_one_ru_font_1",
    )

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun singlePlaceRussianDoubleFont() =
    capturePlaceChoice(
      places = listOf(ONE_PLACE),
      name = "checkin_place_one_ru_font_2",
    )

  @Test
  fun fiveLongPlacesEnglish() =
    capturePlaceChoice(
      places = LONG_PLACES_EN,
      name = "checkin_place_five_long_en_font_1",
    )

  @Test
  @Config(fontScale = 2f)
  fun fiveLongPlacesEnglishDoubleFont() =
    capturePlaceChoice(
      places = LONG_PLACES_EN,
      name = "checkin_place_five_long_en_font_2",
    )

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun fiveLongPlacesRussian() =
    capturePlaceChoice(
      places = LONG_PLACES_RU,
      name = "checkin_place_five_long_ru_font_1",
    )

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun fiveLongPlacesRussianDoubleFont() =
    capturePlaceChoice(
      places = LONG_PLACES_RU,
      name = "checkin_place_five_long_ru_font_2",
    )

  private fun label(id: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id)

  private fun assertWithinScreen(text: String) {
    val bounds =
      compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    val screen = compose.onRoot().fetchSemanticsNode().size
    assertTrue(
      "$text is clipped horizontally: $bounds",
      bounds.left >= 0f && bounds.right <= screen.width.toFloat(),
    )
    assertTrue(
      "$text is clipped vertically: $bounds",
      bounds.top >= 0f && bounds.bottom <= screen.height.toFloat(),
    )
  }

  private fun capturePlaces(settings: ThemeSettings, name: String) {
    val theme = mutableStateOf(settings)
    val kettlebell = EquipmentRef.BuiltIn(Equipment.Kettlebell)
    compose.setContent {
      AppTheme(theme.value) {
        CheckinScreen(
          state =
            CheckinUiState(
              minutes = CheckinUiState.LONG_MINUTES,
              places =
                listOf(
                  Place(DefaultInventory.GYM_ID, DefaultInventory.GYM_NAME, PlaceType.Gym),
                  Place("home", "Home", PlaceType.Home),
                ),
              selectedPlaceId = "home",
              carriedPool = setOf(kettlebell, EquipmentRef.BuiltIn(Equipment.Band)),
              carried = setOf(kettlebell),
            ),
          onMinutes = {},
          onEnergy = {},
          onToggleArea = {},
          onNote = {},
          onGenerate = {},
        )
      }
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }

  private fun capturePlaceChoice(places: List<Place>, name: String) {
    val theme = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))
    compose.setContent {
      AppTheme(theme.value) {
        CheckinScreen(
          state = CheckinUiState(places = places, selectedPlaceId = places.first().id),
          onMinutes = {},
          onEnergy = {},
          onToggleArea = {},
          onNote = {},
          onGenerate = {},
        )
      }
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }

  private fun capture(
    mode: ThemeMode,
    filled: Boolean,
    name: String,
    dictationButton: DictationButtonState? = null,
  ) = capture(ThemeSettings(mode = mode), filled, name, dictationButton)

  private fun capture(
    settings: ThemeSettings,
    filled: Boolean,
    name: String,
    dictationButton: DictationButtonState? = null,
  ) {
    val theme = mutableStateOf(settings)
    compose.setContent {
      AppTheme(theme.value) {
        if (filled) {
          CheckinScreen(
            state =
              CheckinUiState(
                minutes = CheckinUiState.LONG_MINUTES,
                energy = 4,
                soreAreas = setOf(BodyArea.LowerBack, BodyArea.Neck),
                note = "Rack is busy",
              ),
            onMinutes = {},
            onEnergy = {},
            onToggleArea = {},
            onNote = {},
            onGenerate = {},
            dictationButton = dictationButton,
          )
        } else {
          CheckinScreen()
        }
      }
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }

  private companion object {
    val ONE_PLACE = Place(DefaultInventory.GYM_ID, DefaultInventory.GYM_NAME, PlaceType.Gym)

    val LONG_PLACES_EN =
      longPlaces(
        "long-en",
        listOf(
          "Riverside Community Sports Center",
          "Downtown Strength and Conditioning Club",
          "Neighborhood Park Outdoor Training Area",
          "Home Garage Weightlifting Corner",
          "Hilltop Athletic Performance Studio",
        ),
      )

    val LONG_PLACES_RU =
      longPlaces(
        "long-ru",
        listOf(
          "Физкультурно-оздоровительный комплекс Заречье",
          "Спортивный клуб Северный ветер",
          "Тренажёрный зал на Набережной",
          "Домашняя площадка в гостиной",
          "Парк культуры и отдыха Сосновка",
        ),
      )

    private fun longPlaces(prefix: String, names: List<String>): List<Place> =
      names.mapIndexed { index, name ->
        Place("$prefix-$index", name, PlaceType.Gym)
      }
  }
}
