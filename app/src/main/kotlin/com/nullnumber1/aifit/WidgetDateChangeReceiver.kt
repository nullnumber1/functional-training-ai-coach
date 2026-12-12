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
 * Refreshes the next-workout widget on `ACTION_DATE_CHANGED`, `ACTION_TIME_CHANGED` (`TIME_SET`)
 * and `ACTION_TIMEZONE_CHANGED` so the "days since last workout" label updates across midnight or
 * clock edits without introducing WorkManager.
 */
class WidgetDateChangeReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action !in HANDLED_ACTIONS) return
    val app = context.applicationContext as? AifitApp ?: return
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
