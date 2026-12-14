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
import com.nullnumber1.aifit.core.ai.geocoding.GeocodingMatch
import com.nullnumber1.aifit.core.model.GeoPoint
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.settings.sheet.LocationSection
import com.nullnumber1.aifit.features.settings.vm.LocationSearchUi
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
class SettingsLocationScreenshotTest {
  @get:Rule val compose = createComposeRule()
  private val themeSettings = mutableStateOf(ThemeSettings())

  @Test fun locationResultsLight() = capture(ThemeMode.Light, 1f, "location_results_light")

  @Test fun locationResultsDark() = capture(ThemeMode.Dark, 1f, "location_results_dark")

  @Test fun locationResultsFontScaleTwo() = capture(ThemeMode.Light, 2f, "location_results_font_2")

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun locationNarrowFontScaleTwo() {
    compose.setContent {
      AppTheme(themeSettings.value) { Surface(Modifier.fillMaxSize()) { LongEnglishLocation() } }
    }
    compose.waitForIdle()
    compose.assertNoMidWordLineBreaks()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/location_results_en_narrow_font_2.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }

  @Test fun locationEmpty() = captureState(LocationSearchUi.Empty, "location_empty_light")

  @Test fun locationError() = captureState(LocationSearchUi.Error, "location_error_light")

  @Test fun locationDenied() = captureState(LocationSearchUi.Denied, "location_denied_light")

  @Test
  fun locationUnavailable() =
    captureState(LocationSearchUi.Unavailable, "location_unavailable_light")

  @Test
  fun locationCurrentProgressFont1() =
    captureStateScaled(LocationSearchUi.CurrentLocationLoading, 1f, "location_progress_light")

  @Test
  fun locationCurrentProgressFont2() =
    captureStateScaled(LocationSearchUi.CurrentLocationLoading, 2f, "location_progress_font_2")

  @Test
  fun locationOffFont1() =
    captureStateScaled(LocationSearchUi.LocationOff, 1f, "location_off_light")

  @Test
  fun locationOffFont2() =
    captureStateScaled(LocationSearchUi.LocationOff, 2f, "location_off_font_2")

  @Test
  fun locationUnavailableFont2() =
    captureStateScaled(LocationSearchUi.Unavailable, 2f, "location_unavailable_font_2")

  private fun capture(mode: ThemeMode, scale: Float, name: String) {
    themeSettings.value = ThemeSettings(mode = mode)
    compose.setContent {
      val density = LocalDensity.current.density
      CompositionLocalProvider(LocalDensity provides Density(density, fontScale = scale)) {
        AppTheme(themeSettings.value) {
          Surface(Modifier.fillMaxSize()) { LocationReference() }
        }
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    if (scale == 2f) compose.assertNoMidWordLineBreaks()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }

  private fun captureState(search: LocationSearchUi, name: String) =
    captureStateScaled(search, 1f, name)

  private fun captureStateScaled(search: LocationSearchUi, scale: Float, name: String) {
    compose.setContent {
      val density = LocalDensity.current.density
      CompositionLocalProvider(LocalDensity provides Density(density, fontScale = scale)) {
        AppTheme(themeSettings.value) { Surface(Modifier.fillMaxSize()) { LocationStatus(search) } }
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    if (scale == 2f) compose.assertNoMidWordLineBreaks()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }
}

@Composable
private fun LocationStatus(search: LocationSearchUi) {
  LocationSection(location = null, query = "", search = search, onEvent = {})
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h1800dp-xxhdpi")
class SettingsLocationRussianScreenshotTest {
  @get:Rule val compose = createComposeRule()
  private val themeSettings = mutableStateOf(ThemeSettings())

  @Test
  fun locationResultsRu() {
    compose.setContent {
      AppTheme(themeSettings.value) { Surface(Modifier.fillMaxSize()) { LocationReference() } }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/location_results_ru.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun locationResultsRussianFont1() = captureRussianLocation("location_results_ru_font_1")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun locationResultsRussianFont2() = captureRussianLocation("location_results_ru_font_2")

  @Test
  fun locationProgressRussianFont1() =
    captureRussianState(LocationSearchUi.CurrentLocationLoading, 1f, "location_progress_ru_font_1")

  @Test
  fun locationProgressRussianFont2() =
    captureRussianState(LocationSearchUi.CurrentLocationLoading, 2f, "location_progress_ru_font_2")

  @Test
  fun locationOffRussianFont1() =
    captureRussianState(LocationSearchUi.LocationOff, 1f, "location_off_ru_font_1")

  @Test
  fun locationOffRussianFont2() =
    captureRussianState(LocationSearchUi.LocationOff, 2f, "location_off_ru_font_2")

  @Test
  fun locationUnavailableRussianFont1() =
    captureRussianState(LocationSearchUi.Unavailable, 1f, "location_unavailable_ru_font_1")

  @Test
  fun locationUnavailableRussianFont2() =
    captureRussianState(LocationSearchUi.Unavailable, 2f, "location_unavailable_ru_font_2")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun locationNarrowRussianFont2() {
    compose.setContent {
      AppTheme(themeSettings.value) {
        Surface(Modifier.fillMaxSize()) { RussianLocationReference() }
      }
    }
    compose.waitForIdle()
    compose.assertNoMidWordLineBreaks()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/location_results_ru_narrow_font_2.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }

  private fun captureRussianLocation(name: String) {
    compose.setContent {
      AppTheme(themeSettings.value) {
        Surface(Modifier.fillMaxSize()) { RussianLocationReference() }
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }

  private fun captureRussianState(search: LocationSearchUi, scale: Float, name: String) {
    compose.setContent {
      val density = LocalDensity.current.density
      CompositionLocalProvider(LocalDensity provides Density(density, fontScale = scale)) {
        AppTheme(themeSettings.value) { Surface(Modifier.fillMaxSize()) { LocationStatus(search) } }
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    if (scale == 2f) compose.assertNoMidWordLineBreaks()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }
}

@Composable
private fun RussianLocationReference() {
  LocationSection(
    location = GeoPoint(55.7558, 37.6173),
    query = "Москва, улица Ленина",
    search =
      LocationSearchUi.Results(
        listOf(
          GeocodingMatch(
            "Москва, улица Ленина, 12",
            "Спортивный комплекс с залом и бассейном",
            "Россия",
            GeoPoint(55.7558, 37.6173),
          ),
        ),
      ),
    onEvent = {},
  )
}

@Composable
private fun LongEnglishLocation() {
  LocationSection(
    location = GeoPoint(52.52, 13.41),
    query = "Berlin, Friedrichstrasse 123",
    search =
      LocationSearchUi.Results(
        listOf(
          GeocodingMatch(
            "Berlin, Friedrichstrasse 123, business center",
            "Sports complex with a training hall and a pool",
            "Germany",
            GeoPoint(52.52, 13.405),
          ),
        ),
      ),
    onEvent = {},
  )
}

@Composable
private fun LocationReference() {
  LocationSection(
    location = GeoPoint(52.52, 13.41),
    query = "Berlin",
    search =
      LocationSearchUi.Results(
        listOf(GeocodingMatch("Berlin", "Berlin", "Germany", GeoPoint(52.52, 13.405))),
      ),
    onEvent = {},
  )
}
