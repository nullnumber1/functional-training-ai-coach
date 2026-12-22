package com.nullnumber1.aifit.widget.acceptance

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.session.GlanceSessionManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.widget.WidgetState
import com.nullnumber1.aifit.widget.trace
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

/** Probe only: prints every step of an update of a running widget session. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en", application = LiveWidgetApp::class)
class WidgetSessionTraceTest {
  private val app: LiveWidgetApp
    get() = ApplicationProvider.getApplicationContext()

  private var openHost: LiveWidgetHost? = null

  @AfterTest
  fun closeHost() {
    openHost?.close()
  }

  @Test
  fun `one update as in the acceptance tests`() {
    val host = started()
    host.update()
    finish(host) { false }
  }

  @Test
  fun `one update after the first frame has settled`() {
    val host = started()
    host.settle()
    host.update()
    finish(host) { false }
  }

  @Test
  fun `one update with snapshot notifications sent by the test`() {
    val host = started()
    host.update()
    finish(host) {
      Snapshot.sendApplyNotifications()
      false
    }
  }

  @Test
  fun `a second update after the first one`() {
    val host = started()
    host.update()
    host.settle()
    trace("second update")
    host.update()
    finish(host) { false }
  }

  private fun started(): LiveWidgetHost {
    ShadowLog.stream = System.out
    app.store(WidgetState.NoNext(0))
    val host = LiveWidgetHost(app, DpSize(360.dp, 217.dp)).also { openHost = it }
    host.start("Last workout today")
    trace("started")
    running(host)
    app.store(runningWorkout())
    return host
  }

  private fun finish(host: LiveWidgetHost, each: () -> Boolean) {
    trace("update returned")
    val shown = host.pumpUntil { each() || WORKOUT_TITLE in host.texts() }
    trace("shown=$shown texts=${host.texts()}")
    running(host)
    assertTrue(shown, "the widget shows ${host.texts()}")
  }

  private fun running(host: LiveWidgetHost) {
    val state =
      CoroutineScope(Dispatchers.Default).async {
        GlanceSessionManager.runWithLock {
          "running=${isSessionRunning(app, KEY)} session=${getSession(KEY)?.hashCode()}"
        }
      }
    host.pumpUntil { state.isCompleted }
    trace(if (state.isCompleted) state.getCompleted() else "session state unknown")
  }

  private companion object {
    const val KEY = "appWidget-630"
  }
}
