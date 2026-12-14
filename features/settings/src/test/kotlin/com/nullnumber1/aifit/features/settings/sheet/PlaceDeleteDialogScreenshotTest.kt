package com.nullnumber1.aifit.features.settings.sheet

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
class PlaceDeleteDialogScreenshotTest {
  @get:Rule val compose = createComposeRule()

  @Test fun light() = capture(ThemeMode.Light, "place_delete_dialog_light")

  @Test fun dark() = capture(ThemeMode.Dark, "place_delete_dialog_dark")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun russianLight() = captureRussian("place_delete_dialog_ru_light")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun russianLargeFontLight() = captureRussian("place_delete_dialog_ru_large_font_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun narrowFontScaleTwoEnglish() =
    captureNarrow("place_delete_dialog_en_narrow_font_2", LONG_PLACE_EN)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun narrowFontScaleTwoRussian() =
    captureNarrow("place_delete_dialog_ru_narrow_font_2", LONG_PLACE_RU)

  private fun captureNarrow(name: String, place: String) {
    val settings = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))
    compose.setContent {
      AppTheme(settings.value) { PlaceDeleteDialog(place, {}, {}) }
    }
    compose.waitForIdle()
    compose.assertNoMidWordLineBreaks()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }

  private fun captureRussian(name: String) = capture(ThemeMode.Light, name, LONG_PLACE_RU)

  private fun capture(mode: ThemeMode, name: String, place: String = "Gym") {
    val settings = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent {
      AppTheme(settings.value) { PlaceDeleteDialog(place, {}, {}) }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }
}

private const val LONG_PLACE_EN = "Fitness room with functional training zone and machines"
private const val LONG_PLACE_RU = "Спортивный зал с зоной функциональной подготовки и тренажерами"
