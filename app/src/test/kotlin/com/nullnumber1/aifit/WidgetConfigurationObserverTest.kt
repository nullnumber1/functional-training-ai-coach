package com.nullnumber1.aifit

import android.app.Application
import android.os.LocaleList
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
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
    val changes = WidgetConfigurationChanges(english)
    var updates = 0
    val job = changes.observe(this) { updates++ }
    changes.report(english.copy())
    runCurrent()
    assertEquals(0, updates)

    for ((index, value) in listOf(russian, russian.copy(fontScale = 2f), english).withIndex()) {
      changes.report(value)
      changes.report(value.copy())
      runCurrent()
      assertEquals(index + 1, updates, "after $value")
    }
    job.cancel()
  }

  @Test
  fun `a change before the observer runs is not lost`() = runTest {
    val changes = WidgetConfigurationChanges(english)
    var updates = 0
    val job = changes.observe(this) { updates++ }
    changes.report(russian)
    runCurrent()

    assertEquals(1, updates)
    job.cancel()
  }

  @Test
  fun `a failed refresh ends the waiting and does not stop later ones`() = runTest {
    val changes = startedChanges()
    var attempts = 0
    val job =
      changes.observe(this) {
        attempts++
        if (attempts == 1) error("synthetic widget failure")
      }
    val waiting = launch { changes.awaitRefresh(changes.report(russian)) }
    runCurrent()
    assertTrue(waiting.isCompleted)

    changes.report(english)
    runCurrent()

    assertEquals(2, attempts)
    job.cancel()
  }

  @Test
  fun `a change back during a refresh is waited for`() = runTest {
    val changes = startedChanges()
    val gate = Channel<Unit>()
    val job = changes.observe(this) { gate.receive() }
    val there = launch { changes.awaitRefresh(changes.report(russian)) }
    runCurrent()
    val back = launch { changes.awaitRefresh(changes.report(english)) }
    runCurrent()
    assertFalse(there.isCompleted, "the first refresh has not ended")
    assertFalse(back.isCompleted, "the first refresh has not ended")

    gate.send(Unit)
    runCurrent()
    assertTrue(there.isCompleted)
    assertFalse(back.isCompleted, "the refresh after the change back has not ended")

    gate.send(Unit)
    runCurrent()
    assertTrue(back.isCompleted)
    job.cancel()
  }

  @Test
  fun `changes that end in the configuration of the running refresh are refreshed again`() =
    runTest {
      val changes = startedChanges()
      val gate = Channel<Unit>()
      var updates = 0
      val job =
        changes.observe(this) {
          gate.receive()
          updates++
        }
      changes.report(russian)
      runCurrent()
      changes.report(english)
      val last = changes.report(russian)
      val waiting = launch { changes.awaitRefresh(last) }

      gate.send(Unit)
      runCurrent()
      assertEquals(1, updates)
      assertFalse(waiting.isCompleted)

      gate.send(Unit)
      runCurrent()
      assertEquals(2, updates)
      assertTrue(waiting.isCompleted)
      job.cancel()
    }

  @Test
  fun `the first event of a new process waits for all refreshes of the start`() = runTest {
    val changes = WidgetConfigurationChanges(russian)
    val gate = Channel<Unit>()
    val workouts = changes.trackStart { gate.receive() }
    val appearance = changes.trackStart { gate.receive() }
    launch { workouts.updateAll() }
    launch { appearance.updateAll() }
    val waiting = launch { changes.awaitRefresh(changes.report(russian)) }
    runCurrent()
    gate.send(Unit)
    runCurrent()
    assertFalse(waiting.isCompleted, "one refresh of the start has not ended")

    gate.send(Unit)
    runCurrent()

    assertTrue(waiting.isCompleted)
  }

  @Test
  fun `waiting ends at the limit when the start never refreshes`() = runTest {
    val changes = WidgetConfigurationChanges(russian)
    changes.trackStart {}
    val waiting = launch { changes.awaitRefresh(changes.report(russian)) }
    advanceTimeBy(WidgetConfigurationChanges.WAIT_LIMIT)
    assertFalse(waiting.isCompleted)

    runCurrent()

    assertTrue(waiting.isCompleted)
  }

  /** Changes of a process whose first refresh is over. */
  private suspend fun startedChanges(): WidgetConfigurationChanges {
    val changes = WidgetConfigurationChanges(english)
    changes.trackStart {}.updateAll()
    return changes
  }
}
