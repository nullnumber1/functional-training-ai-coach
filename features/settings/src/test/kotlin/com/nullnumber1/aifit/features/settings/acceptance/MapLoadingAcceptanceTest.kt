package com.nullnumber1.aifit.features.settings.acceptance

import android.content.Context
import android.view.View
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.GeoPoint
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.settings.map.FakeMapHostFactory
import com.nullnumber1.aifit.features.settings.map.MapCamera
import com.nullnumber1.aifit.features.settings.map.MapDefaults
import com.nullnumber1.aifit.features.settings.map.MapEditor
import com.nullnumber1.aifit.features.settings.map.MapEditorTags
import com.nullnumber1.aifit.features.settings.map.MapHost
import com.nullnumber1.aifit.features.settings.map.MapHostFactory
import com.nullnumber1.aifit.features.settings.map.MapLoadState
import com.nullnumber1.aifit.features.settings.map.MapPalette
import com.nullnumber1.aifit.features.settings.map.mapPalette
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The bottom inset of the low window in the report. */
private const val BOTTOM_INSET_DP = 24

/**
 * The actions block pads itself above Set location, so a loading indicator centered on either edge
 * of the visible actions is accepted; the gaps may differ by that padding.
 */
private val ACTIONS_PADDING = 16.dp

/** Centering is checked with the actions padding and one dp of rounding slack. */
private val CENTER_TOLERANCE = ACTIONS_PADDING + 1.dp

/** Rounding of the layout to whole pixels. */
private const val EDGE_TOLERANCE_PX = 1f

/** Per-channel tolerance of a solid background color. */
private const val COLOR_TOLERANCE = 4

/**
 * Acceptance tests of #681: the loading indicator of the map picker takes the free height above the
 * actions instead of the whole window, so Set location and Cancel never cover it. It stays centered
 * in whatever is left, and the loading background still fills the window.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class MapLoadingAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private var bottomInsetPx = 0f
  private var loadingBackground = Color.Unspecified

  @Test
  @Config(qualifiers = "ru-w740dp-h360dp-land-xxhdpi", fontScale = 2f)
  fun `the loading indicator is whole in the low window of the report`() {
    showLoading()
    assertWhole("740 x 360, ru, font scale 2")
  }

  @Test
  fun `the loading indicator is centered above the actions in a normal window in English at font scale one`() =
    assertCentered("normal, en, font scale 1")

  @Test
  @Config(fontScale = 2f)
  fun `the loading indicator is centered above the actions in a normal window in English at font scale two`() =
    assertCentered("normal, en, font scale 2")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `the loading indicator is centered above the actions in a normal window in Russian at font scale one`() =
    assertCentered("normal, ru, font scale 1")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `the loading indicator is centered above the actions in a normal window in Russian at font scale two`() =
    assertCentered("normal, ru, font scale 2")

  @Test
  @Config(qualifiers = "en-w740dp-h360dp-land-xxhdpi")
  fun `the loading indicator is centered above the actions in a low window in English at font scale one`() =
    assertCentered("low, en, font scale 1")

  @Test
  @Config(qualifiers = "en-w740dp-h360dp-land-xxhdpi", fontScale = 2f)
  fun `the loading indicator is centered above the actions in a low window in English at font scale two`() =
    assertCentered("low, en, font scale 2")

  @Test
  @Config(qualifiers = "ru-w740dp-h360dp-land-xxhdpi")
  fun `the loading indicator is centered above the actions in a low window in Russian at font scale one`() =
    assertCentered("low, ru, font scale 1")

  @Test
  @Config(qualifiers = "ru-w740dp-h360dp-land-xxhdpi", fontScale = 2f)
  fun `the loading indicator is centered above the actions in a low window in Russian at font scale two`() =
    assertCentered("low, ru, font scale 2")

  @Test
  @Config(qualifiers = "ru-w740dp-h360dp-land-xxhdpi", fontScale = 2f)
  fun `the loading background covers the whole window`() {
    showLoading()

    val bitmap =
      compose
        .onNodeWithTag(MapEditorTags.MAP, useUnmergedTree = true)
        .captureToImage()
        .asAndroidBitmap()
    val expected = loadingBackground
    val corners =
      listOf(
        Triple("top left", 0, 0),
        Triple("top right", bitmap.width - 1, 0),
        Triple("bottom left", 0, bitmap.height - 1),
        Triple("bottom right", bitmap.width - 1, bitmap.height - 1),
      )
    for ((name, x, y) in corners) {
      assertSameColor("$name corner", Color(bitmap.getPixel(x, y)), expected)
    }
  }

  @Test
  @Config(qualifiers = "ru-w740dp-h360dp-land-xxhdpi", fontScale = 2f)
  fun `a dropped request shows the error and retry brings the whole indicator back`() {
    val factory = ControllableMapHostFactory()
    show(factory)
    val set = bounds(MapEditorTags.SET)
    val cancel = bounds(MapEditorTags.CANCEL)
    assertWhole("loading")

    compose.runOnIdle { factory.host.drop() }
    compose.waitForIdle()

    compose.onNodeWithTag(MapEditorTags.LOADING, useUnmergedTree = true).assertDoesNotExist()
    compose.onNodeWithTag(MapEditorTags.RETRY).assertExists()
    assertActions(set, cancel, "error")

    compose.onNodeWithTag(MapEditorTags.RETRY).performClick()
    compose.waitForIdle()

    compose.onNodeWithTag(MapEditorTags.LOADING, useUnmergedTree = true).assertExists()
    assertWhole("after retry")
    assertActions(set, cancel, "after retry")
  }

  /** The indicator is whole: clear of both actions and inside the safe drawing area. */
  private fun assertWhole(name: String) {
    val map = bounds(MapEditorTags.MAP)
    val loading = bounds(MapEditorTags.LOADING)
    val set = bounds(MapEditorTags.SET)
    val cancel = bounds(MapEditorTags.CANCEL)

    assertTrue(
      "$name: Set location covers the indicator: $loading, $set",
      loading.bottom <= set.top,
    )
    assertTrue(
      "$name: Cancel covers the indicator: $loading, $cancel",
      loading.bottom <= cancel.top,
    )
    assertTrue(
      "$name: the indicator leaves the safe area at the top: $loading, $map",
      loading.top >= map.top,
    )
    assertTrue(
      "$name: the indicator leaves the safe area at the bottom: $loading, $map",
      loading.bottom <= map.bottom - bottomInsetPx,
    )
    assertTrue(
      "$name: the indicator leaves the safe area at the left: $loading, $map",
      loading.left >= map.left,
    )
    assertTrue(
      "$name: the indicator leaves the safe area at the right: $loading, $map",
      loading.right <= map.right,
    )
  }

  /** The indicator sits in the middle of the height above Set location. */
  private fun assertCentered(name: String) {
    showLoading()
    assertWhole(name)
    val map = bounds(MapEditorTags.MAP)
    val loading = bounds(MapEditorTags.LOADING)
    val set = bounds(MapEditorTags.SET)
    val above = loading.top - map.top
    val below = set.top - loading.bottom
    assertTrue(
      "$name: not centered above the actions: $above px above, $below px below",
      abs(above - below) <= px(CENTER_TOLERANCE),
    )
  }

  private fun assertActions(set: Rect, cancel: Rect, name: String) {
    assertSameBounds("$name: Set location", set, bounds(MapEditorTags.SET))
    assertSameBounds("$name: Cancel", cancel, bounds(MapEditorTags.CANCEL))
  }

  private fun assertSameBounds(name: String, expected: Rect, actual: Rect) {
    assertEquals(
      "$name moved left: $actual, expected $expected",
      expected.left,
      actual.left,
      EDGE_TOLERANCE_PX,
    )
    assertEquals(
      "$name moved top: $actual, expected $expected",
      expected.top,
      actual.top,
      EDGE_TOLERANCE_PX,
    )
    assertEquals(
      "$name moved right: $actual, expected $expected",
      expected.right,
      actual.right,
      EDGE_TOLERANCE_PX,
    )
    assertEquals(
      "$name moved bottom: $actual, expected $expected",
      expected.bottom,
      actual.bottom,
      EDGE_TOLERANCE_PX,
    )
  }

  private fun assertSameColor(name: String, actual: Color, expected: Color) {
    val difference =
      listOf(actual.red - expected.red, actual.green - expected.green, actual.blue - expected.blue)
        .maxOf { abs(it) } * 255
    assertTrue("$name is $actual, not $expected", difference <= COLOR_TOLERANCE)
  }

  private fun showLoading() = show(FakeMapHostFactory(MapLoadState.Loading))

  private fun show(factory: MapHostFactory, bottomInsetDp: Int = BOTTOM_INSET_DP) {
    val density =
      ApplicationProvider.getApplicationContext<Context>().resources.displayMetrics.density
    bottomInsetPx = (bottomInsetDp * density).roundToInt().toFloat()
    val insets =
      WindowInsetsCompat.Builder()
        .setInsets(
          WindowInsetsCompat.Type.navigationBars(),
          Insets.of(0, 0, 0, bottomInsetPx.roundToInt()),
        )
        .build()
    compose.setContent {
      DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(insets)) {
        AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
          Surface(Modifier.fillMaxSize()) {
            loadingBackground = MaterialTheme.colorScheme.surfaceContainerLow
            MapEditor(
              camera = MapCamera(GeoPoint(52.52, 13.41), MapDefaults.STREET_ZOOM),
              dark = false,
              palette = mapPalette(MaterialTheme.colorScheme),
              onCancel = {},
              onSet = {},
              onCameraMoved = {},
              factory = factory,
            )
          }
        }
      }
    }
    compose.waitForIdle()
  }

  private fun bounds(tag: String): Rect =
    compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

  private fun px(dp: Dp): Float = with(compose.density) { dp.toPx() }
}

/** A map whose load result the test controls: a dropped request, then a retry. */
private class ControllableMapHostFactory : MapHostFactory {
  lateinit var host: ControllableMapHost
    private set

  override fun create(
    context: Context,
    initial: MapCamera,
    dark: Boolean,
    palette: MapPalette,
    onState: (MapLoadState) -> Unit,
  ): MapHost = ControllableMapHost(context, initial, onState).also { host = it }
}

private class ControllableMapHost(
  context: Context,
  initial: MapCamera,
  private val onState: (MapLoadState) -> Unit,
) : MapHost {
  override val view: View = View(context)
  private val cameraFlow = MutableStateFlow(initial)
  override val camera: StateFlow<MapCamera> = cameraFlow

  override fun load(dark: Boolean, palette: MapPalette) = onState(MapLoadState.Loading)

  override fun retry() = onState(MapLoadState.Loading)

  override fun applyStyle(dark: Boolean, palette: MapPalette) = Unit

  override fun moveCamera(camera: MapCamera, animate: Boolean) {
    cameraFlow.value = camera
  }

  override fun setOverlayInsets(left: Int, top: Int, right: Int, bottom: Int) = Unit

  override fun onStart() = Unit

  override fun onResume() = Unit

  override fun onPause() = Unit

  override fun onStop() = Unit

  override fun onDestroy() = Unit

  /** The map request is dropped: the editor shows its error. */
  fun drop() = onState(MapLoadState.Error)
}
