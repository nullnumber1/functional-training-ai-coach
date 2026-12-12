package com.nullnumber1.aifit.features.settings.map

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.GeoPoint
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** F17: a theme change while the editor is open reloads the style in place. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h411dp-xxhdpi")
class MapEditorThemeTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `changing app theme reapplies palette without recreating the editor`() {
    val factory = FakeMapHostFactory()
    val dark = mutableStateOf(false)
    compose.setContent {
      AppTheme(ThemeSettings(mode = if (dark.value) ThemeMode.Dark else ThemeMode.Light)) {
        MapEditor(
          camera = MapCamera(GeoPoint(52.52, 13.41), MapDefaults.STREET_ZOOM),
          dark = dark.value,
          palette = mapPalette(MaterialTheme.colorScheme),
          onCancel = {},
          onSet = {},
          factory = factory,
        )
      }
    }
    compose.waitForIdle()
    val initial = factory.hosts.single().applied
    assertEquals(false, initial?.first)

    compose.runOnIdle { dark.value = true }
    compose.waitForIdle()

    val host = factory.hosts.single()
    assertEquals(true, host.applied?.first)
    assertEquals(true, initial?.second != host.applied?.second)
    compose.onNodeWithTag(MapEditorTags.MAP).assertIsDisplayed()
  }
}
