package com.nullnumber1.aifit.features.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.data.geocoding.GeocodingMatch
import com.nullnumber1.aifit.core.model.GeoPoint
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

  @Test fun locationResultsLight() = capture(ThemeMode.Light, "location_results_light")

  @Test fun locationResultsDark() = capture(ThemeMode.Dark, "location_results_dark")

  private fun capture(mode: ThemeMode, name: String) {
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) {
        Surface(Modifier.fillMaxSize()) {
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
      }
    }
    compose.waitForIdle()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }
}
