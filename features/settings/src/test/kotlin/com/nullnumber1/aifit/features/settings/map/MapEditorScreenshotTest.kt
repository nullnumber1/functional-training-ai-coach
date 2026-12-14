package com.nullnumber1.aifit.features.settings.map

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.GeoPoint
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** F17: the editor is captured with a flat synthetic map, never with native MapLibre. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class MapEditorScreenshotTest {
  @get:Rule val compose = createComposeRule()
  private val themeSettings = mutableStateOf(ThemeSettings())

  @Test
  fun contentLight() =
    capture(MapLoadState.Content, ThemeMode.Light, 1f, "map_editor_content_light")

  @Test
  fun contentDark() = capture(MapLoadState.Content, ThemeMode.Dark, 1f, "map_editor_content_dark")

  @Test
  fun contentFontScaleTwo() =
    capture(MapLoadState.Content, ThemeMode.Light, 2f, "map_editor_content_font_2")

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun contentNarrowFontScaleTwo() {
    show(MapLoadState.Content, ThemeMode.Light, 2f)
    compose.assertNoMidWordLineBreaks()
    compose.assertContrastGuard()
    compose
      .onRoot()
      .captureRoboImage("src/test/screenshots/map_editor_content_en_narrow_font_2.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun contentRussianNarrowFontScaleTwo() {
    show(MapLoadState.Content, ThemeMode.Light, 2f)
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.assertNoMidWordLineBreaks(useUnmergedTree = true)
    compose
      .onRoot()
      .captureRoboImage("src/test/screenshots/map_editor_content_ru_narrow_font_2.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }

  @Test fun loading() = capture(MapLoadState.Loading, ThemeMode.Light, 1f, "map_editor_loading")

  @Test fun error() = capture(MapLoadState.Error, ThemeMode.Light, 1f, "map_editor_error")

  @Test
  fun `pin tip is at the center of the map area`() {
    show(MapLoadState.Content, ThemeMode.Light, 1f)
    val map = compose.onNodeWithTag(MapEditorTags.MAP).fetchSemanticsNode().boundsInRoot
    val pin = compose.onNodeWithTag(MapEditorTags.PIN).fetchSemanticsNode().boundsInRoot
    val tipY = pin.top + pin.height * 22f / 24f
    assertEquals(map.center.x, pin.center.x, 1f)
    assertEquals(map.center.y, tipY, 1f)
    compose.onNodeWithTag(MapEditorTags.PIN).assertIsDisplayed()
  }

  @Test
  fun `actions share the centre line when they fit side by side`() {
    show(MapLoadState.Content, ThemeMode.Light, 1f)
    val cancel = compose.onNodeWithTag(MapEditorTags.CANCEL).fetchSemanticsNode().boundsInRoot
    val set = compose.onNodeWithTag(MapEditorTags.SET).fetchSemanticsNode().boundsInRoot
    assertEquals(cancel.center.y, set.center.y, 1f)
  }

  @Test
  fun `set location is disabled while loading`() {
    show(MapLoadState.Loading, ThemeMode.Light, 1f)
    compose.onNodeWithTag(MapEditorTags.SET).assertIsNotEnabled()
    compose.onNodeWithTag(MapEditorTags.PIN).assertDoesNotExist()
  }

  @Test
  fun `set location is disabled on error`() {
    show(MapLoadState.Error, ThemeMode.Light, 1f)
    compose.onNodeWithTag(MapEditorTags.SET).assertIsNotEnabled()
    compose.onNodeWithTag(MapEditorTags.PIN).assertDoesNotExist()
  }

  @Test
  fun `set location is enabled with content`() {
    show(MapLoadState.Content, ThemeMode.Light, 1f)
    compose.onNodeWithTag(MapEditorTags.SET).assertIsEnabled()
  }

  private fun capture(state: MapLoadState, mode: ThemeMode, scale: Float, name: String) {
    show(state, mode, scale)
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }

  private fun show(state: MapLoadState, mode: ThemeMode, scale: Float) {
    val surface = if (mode == ThemeMode.Dark) Color(0xFF15171B) else Color(0xFFECEFF1)
    themeSettings.value = ThemeSettings(mode = mode)
    compose.setContent {
      val density = LocalDensity.current.density
      CompositionLocalProvider(LocalDensity provides Density(density, fontScale = scale)) {
        AppTheme(themeSettings.value) {
          Surface(Modifier.fillMaxSize()) {
            MapEditor(
              camera = MapCamera(GeoPoint(52.52, 13.41), MapDefaults.STREET_ZOOM),
              dark = mode == ThemeMode.Dark,
              palette = mapPalette(MaterialTheme.colorScheme),
              onCancel = {},
              onSet = {},
              onCameraMoved = {},
              factory = FakeMapHostFactory(state, surface),
            )
          }
        }
      }
    }
    compose.waitForIdle()
  }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class MapEditorRussianScreenshotTest {
  @get:Rule val compose = createComposeRule()
  private val themeSettings = mutableStateOf(ThemeSettings())

  @Test
  fun contentRu() {
    compose.setContent {
      AppTheme(themeSettings.value) {
        Surface(Modifier.fillMaxSize()) {
          MapEditor(
            camera = MapCamera(GeoPoint(52.52, 13.41), MapDefaults.STREET_ZOOM),
            dark = false,
            palette = mapPalette(MaterialTheme.colorScheme),
            onCancel = {},
            onSet = {},
            onCameraMoved = {},
            factory = FakeMapHostFactory(MapLoadState.Content),
          )
        }
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/map_editor_content_ru.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }
}
