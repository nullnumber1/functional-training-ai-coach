package com.nullnumber1.aifit.features.checkin.today

import android.content.Context
import android.provider.Settings
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Both themes of the new run place sheet (DESIGN.md: one screenshot test per composable). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunPlaceSheetScreenshotTest {

  @get:Rule val compose = createComposeRule()

  private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
  private val originalScale = animatorDurationScale(resolver)

  @Before
  fun pinMotion() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
  }

  @After
  fun restoreMotion() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, originalScale)
  }

  @Test fun light() = capture(ThemeMode.Light, "run_place_sheet_light")

  @Test fun dark() = capture(ThemeMode.Dark, "run_place_sheet_dark")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun oneEnFont1Light() = capture(ThemeMode.Light, "run_place_sheet_one_en_font_1_light", onePlace)

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun oneEnFont1Dark() = capture(ThemeMode.Dark, "run_place_sheet_one_en_font_1_dark", onePlace)

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun oneEnFont2Light() = capture(ThemeMode.Light, "run_place_sheet_one_en_font_2_light", onePlace)

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun oneEnFont2Dark() = capture(ThemeMode.Dark, "run_place_sheet_one_en_font_2_dark", onePlace)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun oneRuFont1Light() = capture(ThemeMode.Light, "run_place_sheet_one_ru_font_1_light", onePlace)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun oneRuFont1Dark() = capture(ThemeMode.Dark, "run_place_sheet_one_ru_font_1_dark", onePlace)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun oneRuFont2Light() = capture(ThemeMode.Light, "run_place_sheet_one_ru_font_2_light", onePlace)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun oneRuFont2Dark() = capture(ThemeMode.Dark, "run_place_sheet_one_ru_font_2_dark", onePlace)

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun severalEnFont2Light() =
    capture(ThemeMode.Light, "run_place_sheet_several_en_font_2_light", severalPlaces)

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun severalEnFont2Dark() =
    capture(ThemeMode.Dark, "run_place_sheet_several_en_font_2_dark", severalPlaces)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun severalRuFont1Light() =
    capture(ThemeMode.Light, "run_place_sheet_several_ru_font_1_light", severalPlaces)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun severalRuFont1Dark() =
    capture(ThemeMode.Dark, "run_place_sheet_several_ru_font_1_dark", severalPlaces)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun severalRuFont2Light() =
    capture(ThemeMode.Light, "run_place_sheet_several_ru_font_2_light", severalPlaces)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun severalRuFont2Dark() =
    capture(ThemeMode.Dark, "run_place_sheet_several_ru_font_2_dark", severalPlaces)

  private fun capture(mode: ThemeMode, name: String, places: List<Place> = severalPlaces) {
    val theme = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent {
      AppTheme(theme.value) {
        Surface {
          RunPlaceSheetContent(
            state = RunPlacesUi(places = places, selectedId = "park"),
            onSelect = {},
            onConfirm = {},
            onDismiss = {},
          )
        }
      }
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }

  private companion object {
    val onePlace = listOf(Place("park", "Riverside Park", PlaceType.Outdoors))
    val severalPlaces = onePlace + Place("home", "Home", PlaceType.Home)
  }
}
