package com.nullnumber1.aifit.features.settings.map

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.material3.lightColorScheme
import androidx.test.core.app.ApplicationProvider
import com.nullnumber1.aifit.core.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** F17: the production factory starts the map runtime before it builds a map view. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MapLibreHostFactoryTest {

  @Test
  fun `runtime is initialized with the application context before the host is built`() {
    val application = ApplicationProvider.getApplicationContext<Application>()
    val screen = ContextWrapper(application)
    val steps = mutableListOf<String>()
    var runtimeContext: Context? = null
    var hostContext: Context? = null
    val fakes = FakeMapHostFactory()
    val factory =
      MapLibreHostFactory(
        initRuntime = { context ->
          steps += "runtime"
          runtimeContext = context
        },
        buildHost = { context, camera, dark, palette, onState ->
          steps += "host"
          hostContext = context
          fakes.create(context, camera, dark, palette, onState)
        },
      )

    factory.create(
      context = screen,
      initial = MapCamera(GeoPoint(0.0, 0.0), MapDefaults.WORLD_ZOOM),
      dark = false,
      palette = mapPalette(lightColorScheme()),
      onState = {},
    )

    assertEquals(listOf("runtime", "host"), steps)
    assertSame(application, runtimeContext)
    assertSame(screen, hostContext)
  }
}
