package com.nullnumber1.aifit.acceptance

import android.app.Activity
import android.app.Application
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.AifitApp
import com.nullnumber1.aifit.WidgetUpdater
import com.nullnumber1.aifit.widget.NextWorkoutWidgetReceiver
import java.time.Duration
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Acceptance tests of #728 for the receiver of the language event: how long it keeps the process
 * alive, and events that arrive while a refresh is running.
 *
 * The event is sent as an ordered broadcast, because its sender is told when the receiver of the
 * app has finished. A refresh is held by a gate, so the order of the steps does not depend on time.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en")
class WidgetLanguageReceiverAcceptanceTest {
  private val app: AifitApp
    get() = ApplicationProvider.getApplicationContext<Application>() as AifitApp

  /** The language of the resources at the start of every refresh. */
  private val refreshes = CopyOnWriteArrayList<String>()
  private val gates = mutableListOf<CompletableDeferred<Unit>>()
  private val live = mutableListOf<LivePinnedWidget>()

  @AfterTest
  fun release() {
    gates.forEach { it.complete(Unit) }
    live.forEach { it.close() }
  }

  /** The process has just started in the new language, and its first refreshes are not over. */
  @Test
  @Config(qualifiers = "ru")
  fun `the event that starts the process is not finished before the first refresh`() {
    bindWidget()
    val gate = holdRefreshes()

    val event = sendLanguageEvent()
    awaitRefresh()
    pumpUntil(HOLD_MS) { event.finished }
    assertFalse(event.finished, "the receiver finished while the first refresh was running")
    gate.complete(Unit)

    assertTrue(pumpUntil { event.finished }, "the receiver never finished after the refresh")
  }

  @Test
  fun `the event of a cached process is not finished before its refresh`() {
    bindWidget()
    finishStart()
    val gate = holdRefreshes()

    RuntimeEnvironment.setQualifiers("+ru")
    val event = sendLanguageEvent()
    awaitRefresh()
    pumpUntil(HOLD_MS) { event.finished }
    assertFalse(event.finished, "the receiver finished while the refresh was running")
    gate.complete(Unit)

    assertTrue(pumpUntil { event.finished }, "the receiver never finished after the refresh")
  }

  @Test
  fun `a refresh that hangs does not hold the receiver longer than the system allows`() {
    bindWidget()
    finishStart()
    holdRefreshes()

    RuntimeEnvironment.setQualifiers("+ru")
    val event = sendLanguageEvent()
    awaitRefresh()
    assertFalse(event.finished, "the receiver did not wait for the refresh at all")

    val finished = pumpUntil { event.finished || event.ageMs() > RECEIVER_LIMIT_MS }
    assertTrue(finished && event.finished, "still not finished after ${event.ageMs()} ms")
  }

  @Test
  fun `a refresh that fails finishes the receiver`() {
    bindWidget()
    finishStart()
    app.widgetUpdaterOverride = WidgetUpdater {
      refreshes += language()
      error("synthetic widget failure")
    }

    RuntimeEnvironment.setQualifiers("+ru")
    val event = sendLanguageEvent()
    awaitRefresh()

    assertTrue(pumpUntil { event.finished }, "the receiver never finished after the failure")
  }

  @Test
  fun `a change back during a refresh starts a refresh in the last language`() {
    bindWidget()
    finishStart()
    val gate = holdRefreshes()

    RuntimeEnvironment.setQualifiers("+ru")
    val first = sendLanguageEvent()
    awaitRefresh()
    assertEquals("ru", refreshes.last(), "setup: the first refresh is in the first language")
    RuntimeEnvironment.setQualifiers("+en")
    val second = sendLanguageEvent()
    gate.complete(Unit)

    assertTrue(
      pumpUntil { refreshes.last() == "en" },
      "no refresh after the change back: $refreshes",
    )
    assertTrue(pumpUntil { first.finished && second.finished }, "a receiver never finished")
    assertRefreshesStop()
    assertEquals("en", refreshes.last(), "languages of the refreshes: $refreshes")
  }

  /** The state of the widget is still being read for the first event when the second one comes. */
  @Test
  fun `a live widget ends in the last language when it changes back during a refresh`() {
    val widget = LivePinnedWidget(app, DpSize(360.dp, 217.dp)).also { live += it }
    widget.start(NO_WORKOUTS_EN)
    val disk = CompletableDeferred<Unit>().also { gates += it }
    val reads = AtomicInteger()
    widget.context.beforeLoad = {
      reads.incrementAndGet()
      disk.await()
    }

    RuntimeEnvironment.setQualifiers("+ru")
    sendLanguageEvent()
    assertTrue(widget.pumpUntil { reads.get() > 0 }, "the first event did not refresh the widget")
    RuntimeEnvironment.setQualifiers("+en")
    sendLanguageEvent()
    disk.complete(Unit)

    widget.settle()
    widget.assertShows(NO_WORKOUTS_EN, "the change back")
    widget.assertQuiet()
    widget.assertShows(NO_WORKOUTS_EN, "the change back, after a late refresh")
  }

  private fun bindWidget() {
    val info =
      AppWidgetProviderInfo().also {
        it.provider = ComponentName(app, NextWorkoutWidgetReceiver::class.java)
      }
    shadowOf(AppWidgetManager.getInstance(app)).addBoundWidget(WIDGET_ID, info)
  }

  /** Every refresh from now on waits for the returned gate. */
  private fun holdRefreshes(): CompletableDeferred<Unit> {
    val gate = CompletableDeferred<Unit>().also { gates += it }
    app.widgetUpdaterOverride = WidgetUpdater {
      refreshes += language()
      gate.await()
    }
    return gate
  }

  /** Lets the refreshes of the app start pass, so that the next one belongs to an event. */
  private fun finishStart() {
    app.widgetUpdaterOverride = WidgetUpdater { refreshes += language() }
    runBlocking {
      app.graph.workouts.all()
      app.graph.settings.appearance.first()
    }
    assertRefreshesStop()
    refreshes.clear()
  }

  private fun language(): String = app.resources.configuration.locales[0].language

  private fun awaitRefresh() =
    assertTrue(pumpUntil { refreshes.isNotEmpty() }, "no refresh of the widget was started")

  private fun assertRefreshesStop() {
    val stopped = pumpUntil {
      val before = refreshes.size
      !pumpUntil(QUIET_MS) { refreshes.size != before }
    }
    assertTrue(stopped, "the refreshes do not stop: $refreshes")
  }

  private fun sendLanguageEvent(): SentEvent {
    val event = SentEvent()
    app.sendOrderedBroadcast(
      Intent(Intent.ACTION_LOCALE_CHANGED).setPackage(app.packageName),
      null,
      event,
      null,
      Activity.RESULT_OK,
      null,
      null,
    )
    shadowOf(Looper.getMainLooper()).idle()
    return event
  }

  private fun pumpUntil(limitMs: Long = WAIT_MS, condition: () -> Boolean): Boolean {
    val deadline = System.nanoTime() + limitMs * NANOS_PER_MS
    while (!condition()) {
      if (System.nanoTime() > deadline) return false
      shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(PUMP_MS))
      runBlocking { delay(PUMP_MS) }
    }
    return true
  }

  /** Runs after every receiver of the app has finished with the event. */
  private class SentEvent : BroadcastReceiver() {
    private val sentAt = System.nanoTime()

    @Volatile
    var finished = false
      private set

    override fun onReceive(context: Context, intent: Intent) {
      finished = true
    }

    fun ageMs(): Long = (System.nanoTime() - sentAt) / NANOS_PER_MS
  }

  private companion object {
    const val NO_WORKOUTS_EN = "No workouts yet"
    const val WIDGET_ID = 7_280

    /** The time a receiver has in the foreground before the system reports it as stuck. */
    const val RECEIVER_LIMIT_MS = 10_000L

    /** Long enough for a receiver that does not wait to finish, short against any real limit. */
    const val HOLD_MS = 1_000L
    const val WAIT_MS = 15_000L
    const val QUIET_MS = 1_000L
    const val PUMP_MS = 25L
    const val NANOS_PER_MS = 1_000_000L
  }
}
