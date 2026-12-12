package com.nullnumber1.aifit.features.settings.map

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.GeoPoint
import com.nullnumber1.aifit.core.ui.theme.AppPalette
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.core.ui.theme.paletteColorScheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** F17: theme changes reload the style only when the mode flips. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h411dp-xxhdpi")
class MapEditorThemeTest {
  private val dispatcher = StandardTestDispatcher()

  @get:Rule val compose = createComposeRule(ComposeUiTestConfig(effectContext = dispatcher))

  @Before fun setUp() = Dispatchers.setMain(dispatcher)

  @After fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `changing app theme reloads the style without recreating the editor`() {
    val factory = FakeMapHostFactory()
    val dark = mutableStateOf(false)
    val palette = mutableStateOf(mapPalette(paletteColorScheme(AppPalette.Classic, false)))
    show(factory, dark, palette)

    settle()
    val initial = factory.hosts.single().applied
    assertEquals(false, initial?.first)
    assertEquals(1, factory.hosts.single().loads)

    compose.runOnIdle { dark.value = true }
    settle()

    val host = factory.hosts.single()
    assertEquals(2, host.loads)
    assertEquals(true, host.applied?.first)
    compose.onNodeWithTag(MapEditorTags.MAP).assertIsDisplayed()
  }

  @Test
  fun `palette-only changes repaint the loaded style without reloading it`() {
    val factory = FakeMapHostFactory()
    val first = mapPalette(paletteColorScheme(AppPalette.Classic, false))
    val second = first.copy(parks = first.labels, labels = first.parks)
    val dark = mutableStateOf(false)
    val palette = mutableStateOf(first)
    show(factory, dark, palette)

    settle()
    compose.runOnIdle { palette.value = second }
    settle()

    val host = factory.hosts.single()
    assertEquals(1, host.loads)
    assertEquals(1, host.applications)
    assertEquals(second, host.applied?.second)
    compose.onNodeWithTag(MapEditorTags.MAP).assertIsDisplayed()
  }

  private fun show(
    factory: FakeMapHostFactory,
    dark: MutableState<Boolean>,
    palette: MutableState<MapPalette>,
  ) {
    compose.setContent {
      AppTheme(ThemeSettings(mode = if (dark.value) ThemeMode.Dark else ThemeMode.Light)) {
        MapEditor(
          camera = MapCamera(GeoPoint(52.52, 13.41), MapDefaults.STREET_ZOOM),
          dark = dark.value,
          palette = palette.value,
          onCancel = {},
          onSet = {},
          onCameraMoved = {},
          factory = factory,
        )
      }
    }
  }

  private fun settle() {
    compose.waitForIdle()
    dispatcher.scheduler.advanceUntilIdle()
    compose.waitForIdle()
  }
}
