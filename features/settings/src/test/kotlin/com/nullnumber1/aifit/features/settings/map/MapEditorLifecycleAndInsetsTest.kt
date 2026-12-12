package com.nullnumber1.aifit.features.settings.map

import android.app.Activity
import android.view.View
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.GeoPoint
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** F17: map editor lifecycle teardown and safe-drawing overlay insets forwarding. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class MapEditorLifecycleAndInsetsTest {
  private val dispatcher = StandardTestDispatcher()

  @get:Rule val compose = createComposeRule(ComposeUiTestConfig(effectContext = dispatcher))

  @Before fun setUp() = Dispatchers.setMain(dispatcher)

  @After fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `closing the editor with cancel pauses stops and destroys the host in order`() {
    val factory = FakeMapHostFactory()
    val open = mutableStateOf(true)
    compose.setContent {
      AppTheme {
        if (open.value) {
          MapEditor(
            camera = MapCamera(GeoPoint(52.52, 13.41), MapDefaults.STREET_ZOOM),
            dark = false,
            palette = mapPalette(MaterialTheme.colorScheme),
            onCancel = { open.value = false },
            onSet = {},
            onCameraMoved = {},
            factory = factory,
          )
        }
      }
    }
    settle()

    compose.onNodeWithTag(MapEditorTags.CANCEL).performClick()
    settle()

    val host = factory.hosts.single()
    assertEquals(listOf("pause", "stop", "destroy"), host.lifecycleEvents.takeLast(3))
  }

  @Test
  fun `editor passes non-negative safe drawing insets to the host`() {
    val factory = FakeMapHostFactory()
    compose.setContent {
      AppTheme {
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
    settle()

    val insets = factory.hosts.single().overlayInsets
    assertNotNull(insets)
    val recorded = insets!!
    assertTrue(recorded.left >= 0)
    assertTrue(recorded.top >= 0)
    assertTrue(recorded.right >= 0)
    assertTrue(recorded.bottom >= 0)
  }

  @Test
  fun `dispatched safe drawing insets arrive at the map host in pixels`() {
    val factory = FakeMapHostFactory()
    var hostView: View? = null
    compose.setContent {
      hostView = LocalView.current
      AppTheme {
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
    settle()

    compose.runOnIdle {
      val view = hostView!!
      WindowCompat.setDecorFitsSystemWindows((view.context as Activity).window, false)
      ViewCompat.dispatchApplyWindowInsets(
        view.rootView,
        WindowInsetsCompat.Builder()
          .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 72, 0, 0))
          .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(16, 0, 24, 96))
          .build(),
      )
    }
    settle()

    assertEquals(
      FakeOverlayInsets(left = 16, top = 72, right = 24, bottom = 96),
      factory.hosts.single().overlayInsets,
    )
  }

  private fun settle() {
    compose.waitForIdle()
    dispatcher.scheduler.advanceUntilIdle()
    compose.waitForIdle()
  }
}
