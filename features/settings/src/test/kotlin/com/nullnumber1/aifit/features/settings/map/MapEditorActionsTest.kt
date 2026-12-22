package com.nullnumber1.aifit.features.settings.map

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The map picker has one primary action, a full-width Set location with an icon, and Cancel on its
 * own line below. Neither covers the pin or the map attribution, also in a low window.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class MapEditorActionsTest {

  @get:Rule val compose = createComposeRule()

  private val settings = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))

  @Test fun `set location is a full width primary action above cancel`() = checkActions()

  @Test
  @Config(qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `actions keep their layout in a narrow window at font scale two`() = checkActions()

  @Test
  @Config(qualifiers = "ru-w740dp-h360dp-land-xxhdpi", fontScale = 2f)
  fun `actions keep their layout in a low window at font scale two`() = checkActions()

  @Test
  @Config(qualifiers = "ru-w740dp-h360dp-land-xxhdpi", fontScale = 2f)
  fun `actions do not cover retry in a low window at font scale two`() {
    render(MapLoadState.Error)

    val retry = compose.onNodeWithTag(MapEditorTags.RETRY).fetchSemanticsNode()
    val set = bounds(MapEditorTags.SET)
    assertTrue(
      "set location covers retry: $set, ${retry.boundsInRoot}",
      retry.boundsInRoot.bottom <= set.top,
    )
    // A retry cut by its scroll area would pass the check above, so it must be visible in full.
    assertEquals("retry is cut", retry.size.height.toFloat(), retry.boundsInRoot.height, 1f)
  }

  @Test
  fun `set location waits for the map`() {
    render(MapLoadState.Loading)
    compose.onNodeWithTag(MapEditorTags.SET).assertIsNotEnabled()
    assertSetHasIcon()
  }

  @Test
  @Config(fontScale = 2f)
  fun contentEnFont2Dark() = capture(ThemeMode.Dark, "map_editor_content_font_2_dark")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun contentRuDark() = capture(ThemeMode.Dark, "map_editor_content_ru_dark")

  @Test
  @Config(qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun contentRuNarrowFont2Dark() =
    capture(ThemeMode.Dark, "map_editor_content_ru_narrow_font_2_dark")

  @Test
  @Config(qualifiers = "ru-w740dp-h360dp-land-xxhdpi", fontScale = 2f)
  fun contentRuLowFont2() = capture(ThemeMode.Light, "map_editor_content_ru_low_font_2")

  private fun checkActions() {
    render(MapLoadState.Content)
    compose.onNodeWithTag(MapEditorTags.SET).assertIsEnabled()
    assertSetHasIcon()

    val map = bounds(MapEditorTags.MAP)
    val set = bounds(MapEditorTags.SET)
    val cancel = bounds(MapEditorTags.CANCEL)
    assertEquals("set location is not full width", map.width - 2 * px(16.dp), set.width, 1f)
    assertTrue(
      "set location is only ${set.height}px tall",
      set.height >= px(AppTheme.sizes.primaryAction) - 1f,
    )
    assertTrue("cancel is not below set location: $cancel, $set", cancel.top >= set.bottom)

    val pin = bounds(MapEditorTags.PIN)
    assertTrue("the actions cover the pin: $set, $pin", set.top >= pin.bottom)
    // The logo and the attribution sit in the top corners of the map, one touch target tall.
    assertTrue(
      "the actions reach the attribution: $set",
      set.top >= map.top + px(AppTheme.sizes.touchTarget),
    )
    compose.assertNoMidWordLineBreaks()
  }

  private fun assertSetHasIcon() {
    compose
      .onNodeWithTag(MapEditorTags.SET, useUnmergedTree = true)
      .assert(hasAnyDescendant(hasTestTag(SET_ICON_TAG)))
  }

  private fun capture(mode: ThemeMode, name: String) {
    settings.value = ThemeSettings(mode = mode)
    render(MapLoadState.Content)
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.assertNoMidWordLineBreaks()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }

  private fun render(state: MapLoadState) {
    val dark = settings.value.mode == ThemeMode.Dark
    val factory = FakeMapHostFactory(state, if (dark) Color(0xFF15171B) else Color(0xFFECEFF1))
    compose.setContent {
      AppTheme(settings.value) {
        Surface(Modifier.fillMaxSize()) {
          MapEditor(
            camera = MapCamera(GeoPoint(52.52, 13.41), MapDefaults.STREET_ZOOM),
            dark = dark,
            palette = mapPalette(MaterialTheme.colorScheme),
            onCancel = {},
            onSet = {},
            onCameraMoved = {},
            factory = factory,
          )
        }
      }
    }
    compose.waitForIdle()
  }

  private fun bounds(tag: String): Rect =
    compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

  private fun px(dp: Dp): Float = with(compose.density) { dp.toPx() }

  private companion object {
    const val SET_ICON_TAG = "map-editor-set-icon"
  }
}
