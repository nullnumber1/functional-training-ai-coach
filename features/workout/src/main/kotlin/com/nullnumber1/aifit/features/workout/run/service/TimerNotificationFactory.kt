package com.nullnumber1.aifit.features.workout.run.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.core.timer.runtime.TimerStatus
import com.nullnumber1.aifit.features.workout.R

/** Builds the ongoing timer notification; sound comes from [TimerTones], not from the channel. */
class TimerNotificationFactory(private val context: Context) {
  fun createChannel() {
    val channel =
      NotificationChannel(
        CHANNEL_ID,
        context.getString(R.string.timer_notification_channel),
        NotificationManager.IMPORTANCE_LOW,
      )
    channel.setSound(null, null)
    NotificationManagerCompat.from(context).createNotificationChannel(channel)
  }

  fun build(status: TimerStatus?): Notification {
    val launch =
      context.packageManager.getLaunchIntentForPackage(context.packageName)
        ?: Intent(Intent.ACTION_MAIN)
          .addCategory(Intent.CATEGORY_LAUNCHER)
          .setPackage(context.packageName)
    val open =
      PendingIntent.getActivity(
        context,
        OPEN_REQUEST,
        launch,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    val builder =
      NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.ic_media_play)
        .setContentIntent(open)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setCategory(Notification.CATEGORY_STOPWATCH)
    if (status == null) {
      return builder
        .setContentTitle(context.getString(R.string.timer_notification_idle))
        .setContentText(context.getString(R.string.timer_notification_idle_text))
        .addAction(
          action(R.string.timer_notification_stop, WorkoutTimerService.ACTION_STOP, STOP_REQUEST),
        )
        .build()
    }
    builder.setContentTitle(title(status))
    subText(status)?.let { builder.setSubText(it) }
    if (status.paused) {
      builder.setContentText(context.getString(R.string.timer_notification_paused))
    } else {
      builder
        .setContentText(context.getString(R.string.timer_notification_hint))
        .setUsesChronometer(true)
        .setChronometerCountDown(true)
        .setWhen(System.currentTimeMillis() + status.state.phaseRemaining.inWholeMilliseconds)
    }
    return builder
      .addAction(
        action(
          if (status.paused) R.string.timer_notification_resume
          else R.string.timer_notification_pause,
          if (status.paused) WorkoutTimerService.ACTION_RESUME
          else WorkoutTimerService.ACTION_PAUSE,
          PAUSE_REQUEST,
        ),
      )
      .addAction(
        action(R.string.timer_notification_skip, WorkoutTimerService.ACTION_SKIP, SKIP_REQUEST),
      )
      .addAction(
        action(R.string.timer_notification_stop, WorkoutTimerService.ACTION_STOP, STOP_REQUEST),
      )
      .build()
  }

  private fun action(label: Int, name: String, request: Int): NotificationCompat.Action =
    NotificationCompat.Action(
      android.R.drawable.ic_media_play,
      context.getString(label),
      PendingIntent.getService(
        context,
        request,
        Intent(context, WorkoutTimerService::class.java).setAction(name),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      ),
    )

  private fun title(status: TimerStatus): String =
    when (status.state.phase) {
      TimerPhase.Countdown -> context.getString(R.string.timer_notification_countdown)
      TimerPhase.Work -> context.getString(R.string.timer_notification_work)
      TimerPhase.Rest -> context.getString(R.string.timer_notification_rest)
      TimerPhase.Finished -> context.getString(R.string.timer_notification_finished)
    }

  private fun subText(status: TimerStatus): String? =
    when (status.state.phase) {
      TimerPhase.Work,
      TimerPhase.Rest ->
        context.getString(
          R.string.timer_notification_round,
          status.state.round,
          status.state.totalRounds,
        )
      TimerPhase.Countdown,
      TimerPhase.Finished -> null
    }

  private companion object {
    const val CHANNEL_ID = "workout_timer"
    const val OPEN_REQUEST = 0
    const val PAUSE_REQUEST = 1
    const val SKIP_REQUEST = 2
    const val STOP_REQUEST = 3
  }
}
