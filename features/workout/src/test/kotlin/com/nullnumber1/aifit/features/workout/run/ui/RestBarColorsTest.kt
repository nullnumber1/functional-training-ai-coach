package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The rest bar must not use the rest phase container: its edge would disappear. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RestBarColorsTest {

  @get:Rule val compose = createComposeRule()

  @Test fun `light scheme uses the surface family`() = checkColors(ThemeMode.Light)

  @Test fun `dark scheme uses the surface family`() = checkColors(ThemeMode.Dark)

  private fun checkColors(mode: ThemeMode) {
    var scheme: ColorScheme? = null
    var colors: RestBarColors? = null
    var restContainer = Color.Unspecified
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) {
        scheme = MaterialTheme.colorScheme
        colors = restBarColors()
        restContainer = phaseColors(RunPhase.Rest).container
      }
    }
    compose.waitForIdle()

    val actual = checkNotNull(colors)
    val expected = checkNotNull(scheme)
    assertEquals(expected.surfaceContainer, actual.container, "container, $mode")
    assertNotEquals(restContainer, actual.container, "container blends into rest background, $mode")
    assertEquals(expected.onSurface, actual.content, "content, $mode")
    assertEquals(expected.tertiary, actual.indicator, "indicator, $mode")
    assertEquals(expected.tertiaryContainer, actual.track, "track, $mode")
  }
}
