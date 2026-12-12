package com.nullnumber1.aifit.features.settings.map

import android.view.View
import android.view.WindowInsetsController
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalView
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** F17: status bar icons follow the map style and the previous appearance is restored on close. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class MapEditorStatusBarTest {
  private val dispatcher = StandardTestDispatcher()

  @get:Rule val compose = createComposeRule(ComposeUiTestConfig(effectContext = dispatcher))

  private val open = mutableStateOf(false)
  private val dark = mutableStateOf(false)
  private var hostView: View? = null

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
    compose.setContent {
      hostView = LocalView.current
      AppTheme {
        if (open.value) {
          MapEditor(
            camera = MapCamera(GeoPoint(52.52, 13.41), MapDefaults.STREET_ZOOM),
            dark = dark.value,
            palette = mapPalette(MaterialTheme.colorScheme),
            onCancel = { open.value = false },
            onSet = {},
            onCameraMoved = {},
            factory = FakeMapHostFactory(),
          )
        }
      }
    }
    settle()
  }

  @After fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `light map uses dark status bar icons`() {
    openEditor(dark = false)

    assertTrue(hasDarkStatusBarIcons())
  }

  @Test
  fun `dark map uses light status bar icons`() {
    openEditor(dark = true)

    assertFalse(hasDarkStatusBarIcons())
  }

  @Test
  fun `closing the editor restores the previous status bar appearance`() {
    setDarkStatusBarIcons(false)
    openEditor(dark = false)
    assertTrue(hasDarkStatusBarIcons())

    closeEditor()

    assertFalse(hasDarkStatusBarIcons())
  }

  @Test
  fun `changing map style flips icons and still restores the original appearance`() {
    setDarkStatusBarIcons(true)
    openEditor(dark = false)
    assertTrue(hasDarkStatusBarIcons())

    compose.runOnIdle { dark.value = true }
    settle()
    assertFalse(hasDarkStatusBarIcons())

    closeEditor()
    assertTrue(hasDarkStatusBarIcons())
  }

  private fun openEditor(dark: Boolean) {
    compose.runOnIdle {
      this@MapEditorStatusBarTest.dark.value = dark
      open.value = true
    }
    settle()
  }

  private fun closeEditor() {
    compose.runOnIdle { open.value = false }
    settle()
  }

  private fun controller(): WindowInsetsController {
    val controller = hostView!!.windowInsetsController
    assertNotNull(controller)
    return controller!!
  }

  private fun hasDarkStatusBarIcons(): Boolean =
    controller().systemBarsAppearance and WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS != 0

  private fun setDarkStatusBarIcons(value: Boolean) {
    compose.runOnIdle {
      controller()
        .setSystemBarsAppearance(
          if (value) WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS else 0,
          WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS,
        )
    }
  }

  private fun settle() {
    compose.waitForIdle()
    dispatcher.scheduler.advanceUntilIdle()
    compose.waitForIdle()
  }
}
