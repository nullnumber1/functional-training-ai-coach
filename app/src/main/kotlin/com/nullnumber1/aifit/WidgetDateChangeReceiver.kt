package com.nullnumber1.aifit

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Refreshes the next-workout widget after midnight and after clock or time zone changes, so the
 * "days since last workout" label stays right, and moves the alarm to the next midnight.
 *
 * Midnight comes from the alarm of [WidgetMidnightRefresh]. `ACTION_DATE_CHANGED` is only an extra:
 * the system does not deliver it to an app in the background. `ACTION_TIME_CHANGED` (`TIME_SET`)
 * and `ACTION_TIMEZONE_CHANGED` are delivered there.
 */
class WidgetDateChangeReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action !in HANDLED_ACTIONS && intent.action != WidgetMidnightRefresh.ACTION) return
    val app = context.applicationContext as? AifitApp ?: return
    WidgetMidnightRefresh.sync(context, now = app.graph.clock().now(), zone = app.graph.zone())
    triggerRefresh(
      scope = app.graph.applicationScope,
      updater = app.widgetUpdater,
      pendingResult = goAsync(),
    )
  }

  internal companion object {
    val HANDLED_ACTIONS =
      setOf(
        Intent.ACTION_DATE_CHANGED,
        Intent.ACTION_TIME_CHANGED,
        Intent.ACTION_TIMEZONE_CHANGED,
      )

    internal fun triggerRefresh(
      scope: CoroutineScope,
      updater: WidgetUpdater,
      pendingResult: PendingResult?,
    ): Job = scope.launch {
      try {
        runCatching { updater.updateAll() }
          .onFailure { error ->
            if (error is CancellationException) throw error
            // Timber's lint check arrives transitively with the map SDK; this module has no Timber
            // API.
            @Suppress("LogNotTimber") Log.w(TAG, "Widget date-change update failed", error)
          }
      } finally {
        pendingResult?.finish()
      }
    }

    private const val TAG = "WidgetDateChangeReceiver"
  }
}
