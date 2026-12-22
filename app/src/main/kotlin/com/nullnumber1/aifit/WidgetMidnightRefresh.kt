package com.nullnumber1.aifit

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.nullnumber1.aifit.widget.NextWorkoutWidgetReceiver
import java.time.ZoneId
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant

/**
 * Keeps one alarm for the next local midnight while a next-workout widget is pinned, so "days since
 * last workout" grows by one overnight.
 *
 * The system holds the alarm, so it outlives the process. It is lost on a reboot; the system then
 * announces the pinned widgets to their provider, and that schedules it again.
 */
internal object WidgetMidnightRefresh {
  const val ACTION = "com.nullnumber1.aifit.action.WIDGET_MIDNIGHT_REFRESH"

  /** An inexact alarm needs no permission; the window still ends early in the night. */
  private val WINDOW = 1.hours

  /**
   * Brings the alarm in line with the pinned widgets. Every call replaces the previous alarm. The
   * widgets are read under the lock, so the last of several calls sees the latest ones.
   */
  @Synchronized
  fun sync(context: Context, now: Instant, zone: ZoneId) {
    val alarms = checkNotNull(context.getSystemService(AlarmManager::class.java))
    if (!hasPinnedWidgets(context)) {
      operation(context, PendingIntent.FLAG_NO_CREATE)?.let(alarms::cancel)
      return
    }
    alarms.setWindow(
      AlarmManager.RTC_WAKEUP,
      nextMidnight(now, zone).toEpochMilliseconds(),
      WINDOW.inWholeMilliseconds,
      checkNotNull(operation(context, PendingIntent.FLAG_UPDATE_CURRENT)),
    )
  }

  private fun operation(context: Context, flag: Int): PendingIntent? =
    PendingIntent.getBroadcast(
      context,
      0,
      Intent(context, WidgetDateChangeReceiver::class.java).setAction(ACTION),
      flag or PendingIntent.FLAG_IMMUTABLE,
    )
}

internal fun hasPinnedWidgets(context: Context): Boolean {
  val provider = ComponentName(context, NextWorkoutWidgetReceiver::class.java)
  return AppWidgetManager.getInstance(context).getAppWidgetIds(provider).isNotEmpty()
}

/** The first moment of the local day after [now], also where a clock change skips 00:00. */
internal fun nextMidnight(now: Instant, zone: ZoneId): Instant =
  now
    .toJavaInstant()
    .atZone(zone)
    .toLocalDate()
    .plusDays(1)
    .atStartOfDay(zone)
    .toInstant()
    .toKotlinInstant()
