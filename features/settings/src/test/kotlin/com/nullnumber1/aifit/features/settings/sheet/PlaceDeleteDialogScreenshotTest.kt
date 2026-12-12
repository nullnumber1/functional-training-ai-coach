package com.nullnumber1.aifit.features.settings.sheet

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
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
  fun russianLight() = capture(ThemeMode.Light, "place_delete_dialog_ru_light")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun russianLargeFontLight() = capture(ThemeMode.Light, "place_delete_dialog_ru_large_font_light")

  private fun capture(mode: ThemeMode, name: String) {
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) { PlaceDeleteDialog("Gym", {}, {}) }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }
}
