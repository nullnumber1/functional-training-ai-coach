package com.nullnumber1.aifit.widget

import android.app.Application
import androidx.compose.material3.lightColorScheme
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class WidgetRefreshTest {
  private val app: Application
    get() = ApplicationProvider.getApplicationContext()

  private val schemes = WidgetColorSchemes(light = lightColorScheme(), dark = null)
  private val first = frame(request = 0)
  private val second = frame(request = 1)

  private fun frame(request: Long) = WidgetFrame(WidgetState.NoNext(0), schemes, request)

  @Test
  fun `every read of the session state is a new refresh`() = runTest {
    val store = WidgetRefreshDefinition.getDataStore(app, "widget")

    assertNotEquals(store.data.first(), store.data.first())
  }

  @Test
  fun `the first refresh keeps the first frame and the next one loads`() = runTest {
    val frames = WidgetFrames(first)
    val initial = WidgetRefresh()

    frames.follow(initial) { error("the first frame is already loaded") }
    assertSame(first, frames.current)

    val next = WidgetRefresh()
    frames.follow(next) { second }
    assertSame(second, frames.current)

    // Another size of the same session asks for the same refresh.
    frames.follow(next) { error("this refresh is already loaded") }
    assertSame(second, frames.current)
  }

  @Test
  fun `a cancelled load leaves the frame and does not count as loaded`() = runTest {
    val frames = WidgetFrames(first)
    frames.follow(WidgetRefresh()) { first }
    val refresh = WidgetRefresh()
    val never = CompletableDeferred<WidgetFrame>()

    val load = launch { frames.follow(refresh) { never.await() } }
    runCurrent()
    load.cancel()
    load.join()
    assertSame(first, frames.current)

    frames.follow(refresh) { second }
    assertSame(second, frames.current)
  }

  @Test
  fun `sizes that follow one refresh load it once`() = runTest {
    val frames = WidgetFrames(first)
    frames.follow(WidgetRefresh()) { first }
    val refresh = WidgetRefresh()
    val loaded = CompletableDeferred<WidgetFrame>()
    var loads = 0

    repeat(3) {
      launch {
        frames.follow(refresh) {
          loads++
          loaded.await()
        }
      }
    }
    runCurrent()
    loaded.complete(second)
    runCurrent()

    assertSame(second, frames.current)
    assertEquals(1, loads)
  }

  @Test
  fun `a session is behind until the frame of the last request is drawn`() = runTest {
    val frames = WidgetFrames(first)
    frames.onDrawn(first)
    assertFalse(frames.isBehind(latest = 0))
    assertTrue(frames.isBehind(latest = 1))

    frames.follow(WidgetRefresh()) { first }
    frames.follow(WidgetRefresh()) { second }
    assertTrue(frames.isBehind(latest = 1), "loaded, but not drawn")

    frames.onDrawn(second)
    assertFalse(frames.isBehind(latest = 1))
    assertTrue(frames.isBehind(latest = 2))
  }

  /** Otherwise a widget whose content always fails would start sessions without end. */
  @Test
  fun `a session that drew nothing does not ask again`() {
    assertFalse(WidgetFrames(first).isBehind(latest = 1))
  }

  @Test
  fun `the palette is computed once until the appearance changes`() {
    val resolved = mutableListOf<WidgetTheme>()
    val cache = WidgetSchemesCache { _, theme ->
      resolved += theme
      WidgetColorSchemes(light = lightColorScheme(), dark = null)
    }
    val light = WidgetTheme(dark = false)
    val dark = WidgetTheme(dark = true)

    val kept = cache.get(app, light)
    assertSame(kept, cache.get(app, light.copy()))
    cache.get(app, dark)
    cache.get(app, light)

    assertEquals(listOf(light, dark, light), resolved)
  }

  @Test
  fun `wallpaper colors are read for every frame`() {
    var resolved = 0
    val cache = WidgetSchemesCache { _, _ ->
      resolved++
      WidgetColorSchemes(light = lightColorScheme(), dark = null)
    }
    val wallpaper = WidgetTheme(dynamicColor = true)

    repeat(2) { cache.get(app, wallpaper) }

    assertEquals(2, resolved)
  }
}
