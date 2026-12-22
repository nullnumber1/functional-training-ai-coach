package com.nullnumber1.aifit

import android.app.Application
import android.os.LocaleList
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class WidgetConfigurationObserverTest {
  private val english = WidgetConfiguration(LocaleList.forLanguageTags("en"), fontScale = 1f)
  private val russian = english.copy(locales = LocaleList.forLanguageTags("ru"))

  @Test
  fun `each change refreshes once and the start value does not`() = runTest {
    val configuration = MutableStateFlow(english)
    var updates = 0
    val job = observeConfigurationForWidget(configuration, this) { updates++ }
    runCurrent()
    assertEquals(0, updates)

    for ((index, value) in listOf(russian, russian.copy(fontScale = 2f), english).withIndex()) {
      configuration.value = value
      configuration.value = value.copy()
      runCurrent()
      assertEquals(index + 1, updates, "after $value")
    }
    job.cancel()
  }

  @Test
  fun `a change before the observer runs is not lost`() = runTest {
    val configuration = MutableStateFlow(english)
    var updates = 0
    val job = observeConfigurationForWidget(configuration, this) { updates++ }
    configuration.value = russian
    runCurrent()

    assertEquals(1, updates)
    job.cancel()
  }

  @Test
  fun `a failed refresh does not stop later ones`() = runTest {
    val configuration = MutableStateFlow(english)
    var attempts = 0
    val job =
      observeConfigurationForWidget(configuration, this) {
        attempts++
        if (attempts == 1) error("synthetic widget failure")
      }
    runCurrent()
    configuration.value = russian
    runCurrent()
    configuration.value = english
    runCurrent()

    assertEquals(2, attempts)
    job.cancel()
  }

  @Test
  fun `waiting ends after the refresh for the last configuration`() = runTest {
    val configuration = MutableStateFlow(english)
    val refreshed = MutableStateFlow(english)
    val gate = Channel<Unit>()
    val observer = observeConfigurationForWidget(configuration, this, refreshed) { gate.receive() }
    configuration.value = russian
    val waiting = launch { awaitWidgetRefresh(configuration, refreshed) }
    runCurrent()
    assertTrue(waiting.isActive, "the refresh has not ended")

    configuration.value = russian.copy(fontScale = 2f)
    gate.send(Unit)
    runCurrent()
    assertTrue(waiting.isActive, "a newer configuration is not refreshed yet")

    gate.send(Unit)
    runCurrent()
    assertTrue(waiting.isCompleted)
    observer.cancel()
  }

  @Test
  fun `waiting ends when nothing changed or the change was taken back`() = runTest {
    val configuration = MutableStateFlow(english)
    val refreshed = MutableStateFlow(english)
    awaitWidgetRefresh(configuration, refreshed)

    configuration.value = russian
    val waiting = launch { awaitWidgetRefresh(configuration, refreshed) }
    runCurrent()
    assertTrue(waiting.isActive)
    configuration.value = english
    runCurrent()

    assertTrue(waiting.isCompleted)
  }

  @Test
  fun `waiting ends after a failed refresh`() = runTest {
    val configuration = MutableStateFlow(english)
    val refreshed = MutableStateFlow(english)
    val observer =
      observeConfigurationForWidget(configuration, this, refreshed) {
        error("synthetic widget failure")
      }
    configuration.value = russian

    awaitWidgetRefresh(configuration, refreshed)

    observer.cancel()
  }
}
