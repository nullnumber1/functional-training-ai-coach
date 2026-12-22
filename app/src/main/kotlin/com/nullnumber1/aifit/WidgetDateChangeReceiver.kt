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
 *
 * `ACTION_LOCALE_CHANGED` comes for the language of the device and of the app alone. It wakes a
 * cached process, which may not know the new configuration, so the widget follows the language
 * without the app being opened. If the configuration arrived by itself, there is no second refresh.
 */
class WidgetDateChangeReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action !in HANDLED_ACTIONS && intent.action != WidgetMidnightRefresh.ACTION) return
    val app = context.applicationContext as? AifitApp ?: return
    if (intent.action == Intent.ACTION_LOCALE_CHANGED) {
      if (hasPinnedWidgets(app)) refresh(app, app.refreshWidgetsForConfiguration())
    } else {
      WidgetMidnightRefresh.sync(context, now = app.graph.clock().now(), zone = app.graph.zone())
      refresh(app, app.widgetUpdater)
    }
  }

  /** Keeps the process awake until [updater] returns. */
  private fun refresh(app: AifitApp, updater: WidgetUpdater) {
    triggerRefresh(
      scope = app.graph.applicationScope,
      updater = updater,
      pendingResult = goAsync(),
    )
  }

  internal companion object {
    val HANDLED_ACTIONS =
      setOf(
        Intent.ACTION_DATE_CHANGED,
        Intent.ACTION_TIME_CHANGED,
        Intent.ACTION_TIMEZONE_CHANGED,
        Intent.ACTION_LOCALE_CHANGED,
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
            @Suppress("LogNotTimber") Log.w(TAG, "Widget update after a system event failed", error)
          }
      } finally {
        pendingResult?.finish()
      }
    }

    private const val TAG = "WidgetDateChangeReceiver"
  }
}
