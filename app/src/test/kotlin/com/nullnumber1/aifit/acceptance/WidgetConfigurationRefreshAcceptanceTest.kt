package com.nullnumber1.aifit.acceptance

import android.app.Application
import android.content.res.Configuration
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.AifitApp
import com.nullnumber1.aifit.WidgetUpdater
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * #630: the running app refreshes pinned widgets when the language or the font scale changes. The
 * platform reports both to the application as a configuration change.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en")
class WidgetConfigurationRefreshAcceptanceTest {
  private val app: AifitApp
    get() = ApplicationProvider.getApplicationContext<Application>() as AifitApp

  private val refreshes = AtomicInteger()
  private val failNext = AtomicBoolean()

  @Test
  fun `a language change refreshes the widgets`() {
    observeRefreshes()

    changeLanguage()

    assertRefreshed("language")
  }

  @Test
  fun `a font scale change refreshes the widgets`() {
    observeRefreshes()

    changeFontScale()

    assertRefreshed("font scale")
  }

  @Test
  fun `a failed refresh does not end the observation of later changes`() {
    observeRefreshes()
    failNext.set(true)

    changeLanguage()
    assertRefreshed("language")
    awaitQuiet()
    changeFontScale()

    assertRefreshed("font scale after a failed refresh")
  }

  /** Counts refreshes from the moment the ones of the app start are over. */
  private fun observeRefreshes() {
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
  }

  private fun changeLanguage() {
    refreshes.set(0)
    RuntimeEnvironment.setQualifiers("+ru")
    app.onConfigurationChanged(Configuration(app.resources.configuration))
  }

  private fun changeFontScale() {
    refreshes.set(0)
    RuntimeEnvironment.setFontScale(2f)
    app.onConfigurationChanged(Configuration(app.resources.configuration))
  }

  private fun assertRefreshed(change: String) {
    var waited = 0L
    while (refreshes.get() == 0 && waited < WAIT_MS) {
      pump()
      waited += PUMP_MS
    }
    assertTrue(refreshes.get() > 0, "no widget refresh after a change of the $change")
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
    const val WAIT_MS = 10_000L
    const val QUIET_MS = 1_000L
    const val PUMP_MS = 25L
  }
}
