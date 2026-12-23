package com.nullnumber1.aifit.acceptance

import android.app.Application
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Intent
import android.content.res.Configuration
import android.os.Looper
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.AifitApp
import com.nullnumber1.aifit.WidgetUpdater
import com.nullnumber1.aifit.widget.NextWorkoutWidgetReceiver
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Acceptance tests of #728 for the language. The system does not report a new configuration to a
 * cached process, but it wakes the app with `ACTION_LOCALE_CHANGED`. So the resources have the new
 * language here, and the application gets no `onConfigurationChanged` unless a test says so.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en")
class WidgetLanguageEventAcceptanceTest {
  private val app: AifitApp
    get() = ApplicationProvider.getApplicationContext<Application>() as AifitApp

  private val refreshes = AtomicInteger()
  private val failNext = AtomicBoolean()
  private val live = mutableListOf<LivePinnedWidget>()

  @AfterTest fun closeWidgets() = live.forEach { it.close() }

  @Test
  fun `the language event refreshes the pinned widgets once`() {
    bind(NextWorkoutWidgetReceiver::class.java.name)
    countRefreshes()

    missLanguageChange("ru")
    sendLanguageEvent()

    assertRefreshedOnce("the language event")
  }

  @Test
  fun `a failed refresh does not stop the next language event`() {
    bind(NextWorkoutWidgetReceiver::class.java.name)
    countRefreshes()
    failNext.set(true)

    missLanguageChange("ru")
    sendLanguageEvent()
    assertRefreshedOnce("the event whose refresh failed")
    refreshes.set(0)
    missLanguageChange("en")
    sendLanguageEvent()

    assertRefreshedOnce("the event after the failed refresh")
  }

  @Test
  fun `the language event refreshes nothing without a pinned widget`() {
    countRefreshes()

    missLanguageChange("ru")
    sendLanguageEvent()

    assertNoRefresh()
  }

  @Test
  fun `the language event refreshes nothing after the widget was removed`() {
    bind(NextWorkoutWidgetReceiver::class.java.name)
    countRefreshes()
    // The shadow cannot forget a widget; one of another provider is not ours either.
    bind("synthetic.other.Widget")

    missLanguageChange("ru")
    sendLanguageEvent()

    assertNoRefresh()
  }

  @Test
  fun `a widget with a live session follows the language event`() {
    val widget = pinLive()

    widget.missLanguageChange("ru")
    sendLanguageEvent()

    widget.assertShows(NO_WORKOUTS_RU, "the event")
    widget.assertQuiet()
  }

  @Test
  fun `a widget whose session ended follows the language event`() {
    val widget = pinLive()
    widget.setDeviceIdle(true)
    widget.pumpUntil(SESSION_END_MS) { false }
    widget.setDeviceIdle(false)

    widget.missLanguageChange("ru")
    sendLanguageEvent()

    widget.assertShows(NO_WORKOUTS_RU, "the event without a session")
  }

  @Test
  fun `several language events in a row end in the last language`() {
    val widget = pinLive()

    widget.missLanguageChange("ru")
    sendLanguageEvent()
    listOf("en", "ru").forEach { language ->
      RuntimeEnvironment.setQualifiers("+$language")
      sendLanguageEvent()
    }

    widget.assertShows(NO_WORKOUTS_RU, "three events")
    widget.settle()
    widget.assertShows(NO_WORKOUTS_RU, "three events, after a late refresh")
  }

  @Test
  fun `the event before the configuration ends in the new language and is quiet`() {
    val widget = pinLive()

    RuntimeEnvironment.setQualifiers("+ru")
    sendLanguageEvent()
    deliverConfiguration()

    widget.assertShows(NO_WORKOUTS_RU, "the event and the configuration")
    widget.assertQuiet()
    widget.assertShows(NO_WORKOUTS_RU, "the event and the configuration, later")
  }

  /** The platform delivers the configuration that it held back before it runs the receiver. */
  @Test
  fun `the configuration before the event ends in the new language and is quiet`() {
    val widget = pinLive()

    RuntimeEnvironment.setQualifiers("+ru")
    deliverConfiguration()
    sendLanguageEvent()

    widget.assertShows(NO_WORKOUTS_RU, "the configuration and the event")
    widget.assertQuiet()
    widget.assertShows(NO_WORKOUTS_RU, "the configuration and the event, later")
  }

  private fun pinLive(): LivePinnedWidget {
    val widget = LivePinnedWidget(app, DpSize(360.dp, 217.dp)).also { live += it }
    widget.start(NO_WORKOUTS_EN)
    return widget
  }

  /** The resources change, and the widget must not know it yet. */
  private fun LivePinnedWidget.missLanguageChange(language: String) {
    RuntimeEnvironment.setQualifiers("+$language")
    settle()
    assertTrue(NO_WORKOUTS_EN in texts(), "setup: refreshed without an event, it shows ${texts()}")
  }

  private fun missLanguageChange(language: String) {
    RuntimeEnvironment.setQualifiers("+$language")
    awaitQuiet()
    assertEquals(0, refreshes.get(), "setup: the app was told about the change")
  }

  private fun sendLanguageEvent() {
    app.sendBroadcast(Intent(Intent.ACTION_LOCALE_CHANGED).setPackage(app.packageName))
    shadowOf(Looper.getMainLooper()).idle()
  }

  private fun deliverConfiguration() {
    app.onConfigurationChanged(Configuration(app.resources.configuration))
  }

  private fun bind(provider: String) {
    val info = AppWidgetProviderInfo().also { it.provider = ComponentName(app, provider) }
    shadowOf(AppWidgetManager.getInstance(app)).addBoundWidget(WIDGET_ID, info)
  }

  /** Counts refreshes from the moment the ones of the app start are over. */
  private fun countRefreshes() {
    app.widgetUpdaterOverride = WidgetUpdater {
      refreshes.incrementAndGet()
      if (failNext.compareAndSet(true, false)) error("synthetic widget failure")
    }
    // The start-up refreshes follow the first read of both stores.
    runBlocking {
      app.graph.workouts.all()
      app.graph.settings.appearance.first()
    }
    awaitQuiet()
    refreshes.set(0)
  }

  private fun assertRefreshedOnce(reason: String) {
    var waited = 0L
    while (refreshes.get() == 0 && waited < WAIT_MS) {
      pump()
      waited += PUMP_MS
    }
    awaitQuiet()
    assertEquals(1, refreshes.get(), "widget refreshes after $reason")
  }

  private fun assertNoRefresh() {
    awaitQuiet()
    assertEquals(0, refreshes.get(), "widget refreshes without a pinned widget")
  }

  private fun awaitQuiet() {
    var quiet = 0L
    var waited = 0L
    var last = refreshes.get()
    while (quiet < QUIET_MS && waited < WAIT_MS) {
      pump()
      waited += PUMP_MS
      val now = refreshes.get()
      quiet = if (now == last) quiet + PUMP_MS else 0L
      last = now
    }
  }

  private fun pump() {
    shadowOf(Looper.getMainLooper()).idle()
    runBlocking { delay(PUMP_MS) }
  }

  private companion object {
    const val NO_WORKOUTS_EN = "No workouts yet"
    const val NO_WORKOUTS_RU = "Тренировок пока нет"
    const val WIDGET_ID = 728
    const val SESSION_END_MS = 8_000L
    const val WAIT_MS = 10_000L
    const val QUIET_MS = 1_000L
    const val PUMP_MS = 25L
  }
}
