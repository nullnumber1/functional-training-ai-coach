package com.nullnumber1.aifit.widget

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.Test
import kotlin.test.assertNotEquals
import kotlin.test.assertSame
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
  private val first = WidgetFrame(WidgetSnapshot(WidgetState.NoNext(0)))
  private val second = WidgetFrame(WidgetSnapshot(WidgetState.NoNext(1)))

  @Test
  fun `every read of the session state is a new refresh`() = runTest {
    val app = ApplicationProvider.getApplicationContext<Application>()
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
}
