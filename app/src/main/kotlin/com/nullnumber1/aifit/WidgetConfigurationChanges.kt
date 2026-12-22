package com.nullnumber1.aifit

import android.content.res.Configuration
import android.os.LocaleList
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** The parts of the device configuration that change the text or the layout of the widget. */
internal data class WidgetConfiguration(val locales: LocaleList, val fontScale: Float)

internal fun Configuration.toWidgetConfiguration(): WidgetConfiguration =
  WidgetConfiguration(locales = locales, fontScale = fontScale)

/**
 * Re-renders pinned widgets when the app language or the font scale changes.
 *
 * The configuration at the start is not a change: a new process already refreshes the widgets
 * through the other observers, which also covers a change made while the process was not running.
 *
 * The system may hold back a new configuration while the process is cached, and it reports the last
 * one when the process leaves that state. A language change wakes the process for
 * [WidgetDateChangeReceiver]. For a font scale change the system itself wakes the process since
 * Android 17, with an update of the pinned widgets; before that it can wait for the next wake-up.
 *
 * Changes are numbered. A change there and back during one refresh ends in a configuration that was
 * refreshed before, but a frame in between may have shown the other one, so it counts as new.
 */
internal class WidgetConfigurationChanges(private var current: WidgetConfiguration) {
  private val reported = MutableStateFlow(0)
  private val refreshed = MutableStateFlow(0)
  private val starts = mutableListOf<CompletableDeferred<Unit>>()

  /**
   * Counts [configuration] as a change if it differs from the last one, and returns the number of
   * the last change. Main thread only.
   */
  fun report(configuration: WidgetConfiguration): Int {
    if (configuration != current) {
      current = configuration
      reported.value++
    }
    return reported.value
  }

  /** Refreshes the widgets after every change. A failed refresh does not stop later ones. */
  fun observe(scope: CoroutineScope, updater: WidgetUpdater): Job = scope.launch {
    reported
      .dropWhile { it == 0 }
      .collect { change ->
        updater.updateIsolated()
        refreshed.value = change
      }
  }

  /**
   * The same [updater]; its first refresh, also a failed one, becomes a part of the start of the
   * process that [awaitRefresh] waits for. Call it before the first [awaitRefresh].
   */
  fun trackStart(updater: WidgetUpdater): WidgetUpdater {
    val started = CompletableDeferred<Unit>().also { starts += it }
    return WidgetUpdater {
      try {
        updater.updateAll()
      } finally {
        started.complete(Unit)
      }
    }
  }

  /**
   * Returns when the refreshes of the start and the refresh for [change] or a later one have ended,
   * at the latest after [WAIT_LIMIT]: a broadcast must not wait for a refresh that never comes.
   */
  suspend fun awaitRefresh(change: Int) {
    withTimeoutOrNull(WAIT_LIMIT) {
      starts.joinAll()
      refreshed.first { it >= change }
    }
  }

  internal companion object {
    /** Below the ten seconds that the system gives a foreground broadcast. */
    val WAIT_LIMIT = 8.seconds
  }
}
