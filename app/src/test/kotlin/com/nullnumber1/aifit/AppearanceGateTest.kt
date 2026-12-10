package com.nullnumber1.aifit

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.data.settings.AppearanceSettings
import com.nullnumber1.aifit.core.data.settings.PaletteSetting
import com.nullnumber1.aifit.core.data.settings.ThemeModeSetting
import com.nullnumber1.aifit.core.ui.theme.AppPalette
import com.nullnumber1.aifit.core.ui.theme.paletteColorScheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The app must not paint default theme colors before DataStore reports the stored appearance. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class AppearanceGateTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `content waits for the stored mode and palette`() {
    val stored = mutableStateOf<AppearanceSettings?>(null)
    var primary = Color.Unspecified
    var surface = Color.Unspecified
    compose.setContent {
      AppearanceGate(stored.value) {
        primary = MaterialTheme.colorScheme.primary
        surface = MaterialTheme.colorScheme.surface
        Text("Appearance")
      }
    }

    compose.onNodeWithText("Appearance").assertIsNotDisplayed()
    assertEquals(Color.Unspecified, primary)
    assertEquals(Color.Unspecified, surface)

    stored.value = AppearanceSettings(ThemeModeSetting.Dark, palette = PaletteSetting.Ocean)
    compose.waitForIdle()
    compose.onNodeWithText("Appearance").assertIsDisplayed()
    val expected = paletteColorScheme(AppPalette.Ocean, dark = true)
    assertEquals(expected.primary, primary)
    assertEquals(expected.surface, surface)
    compose.onRoot().captureRoboImage("src/test/screenshots/appearance_gate.png")
  }
}
