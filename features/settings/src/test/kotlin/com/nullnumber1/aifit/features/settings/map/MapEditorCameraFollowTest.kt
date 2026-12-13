package com.nullnumber1.aifit.features.settings.map

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.junit4.v2.createComposeRule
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
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Only a late coarse fix moves the camera; the live camera echoed back never pulls a drag back. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class MapEditorCameraFollowTest {
  private val dispatcher = StandardTestDispatcher()

  @get:Rule val compose = createComposeRule(ComposeUiTestConfig(effectContext = dispatcher))

  private val start = MapCamera(GeoPoint(39.0, -98.0), MapDefaults.COUNTRY_ZOOM)
  private val camera = mutableStateOf(start)
  private val follow = mutableStateOf<MapCamera?>(null)
  private val factory = FakeMapHostFactory()

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
    compose.setContent {
      AppTheme {
        MapEditor(
          camera = camera.value,
          dark = false,
          palette = mapPalette(MaterialTheme.colorScheme),
          onCancel = {},
          onSet = {},
          onCameraMoved = {},
          follow = follow.value,
          factory = factory,
        )
      }
    }
    settle()
  }

  @After fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `a stale camera echo during a drag does not move the map`() {
    val host = factory.hosts.single()
    val first = MapCamera(GeoPoint(39.5, -97.5), MapDefaults.COUNTRY_ZOOM)
    val further = MapCamera(GeoPoint(40.0, -97.0), MapDefaults.COUNTRY_ZOOM)

    host.pan(further)
    // The controller echoes an earlier frame of the same drag after the map has moved on.
    camera.value = first
    settle()

    assertEquals(emptyList<Pair<MapCamera, Boolean>>(), host.cameraMoves)
    assertEquals(further, host.camera.value)
  }

  @Test
  fun `a late fix moves the shown map once with animation`() {
    val host = factory.hosts.single()
    val fix = MapCamera(GeoPoint(52.5, 13.4), MapDefaults.CURRENT_ZOOM)

    follow.value = fix
    camera.value = fix
    settle()

    assertEquals(listOf(fix to true), host.cameraMoves)
  }

  private fun settle() {
    compose.waitForIdle()
    dispatcher.scheduler.advanceUntilIdle()
    compose.waitForIdle()
  }
}
