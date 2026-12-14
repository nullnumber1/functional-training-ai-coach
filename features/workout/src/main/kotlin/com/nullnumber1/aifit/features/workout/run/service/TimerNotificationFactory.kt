package com.nullnumber1.aifit.features.workout.run.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.VisibleForTesting
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.core.timer.runtime.TimerStatus
import com.nullnumber1.aifit.features.workout.R

/** Builds the ongoing timer notification; sound comes from [TimerTones], not from the channel. */
class TimerNotificationFactory(private val context: Context) {
  fun createChannel() {
    val manager = NotificationManagerCompat.from(context)
    // A channel's importance cannot be raised in place, so existing installs need a new id.
    // Remove the old low-importance channel so it no longer appears in notification settings.
    manager.deleteNotificationChannel(LEGACY_CHANNEL_ID)
    val channel =
      NotificationChannel(
        CHANNEL_ID,
        context.getString(R.string.timer_notification_channel),
        NotificationManager.IMPORTANCE_DEFAULT,
      )
    // DEFAULT importance keeps the notification on a lock screen that hides silent ones; keep it
    // silent by removing the channel sound and vibration, while build() uses only-alert-once.
    channel.setSound(null, null)
    channel.enableVibration(false)
    manager.createNotificationChannel(channel)
  }

  fun build(status: TimerStatus?): Notification {
    val builder =
      NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.ic_media_play)
        .setContentIntent(openIntent())
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setCategory(Notification.CATEGORY_STOPWATCH)
        // A workout timer holds no private data; public visibility shows its time and controls on
        // a lock screen that hides sensitive notification content.
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
    if (status == null) {
      return builder
        .setContentTitle(context.getString(R.string.timer_notification_idle))
        .setContentText(context.getString(R.string.timer_notification_idle_text))
        .addAction(stopAction())
        .build()
    }
    builder.setContentTitle(title(status))
    subText(status)?.let { builder.setSubText(it) }
    setProgress(builder, status)
    // A finished run has no remaining time to count and no phase left to pause or skip: a countdown
    // would keep ticking into negative values in the shade.
    if (status.state.phase != TimerPhase.Finished) addRunControls(builder, status)
    return builder.addAction(stopAction()).build()
  }

  private fun openIntent(): PendingIntent {
    val launch =
      context.packageManager.getLaunchIntentForPackage(context.packageName)
        ?: Intent(Intent.ACTION_MAIN)
          .addCategory(Intent.CATEGORY_LAUNCHER)
          .setPackage(context.packageName)
    return PendingIntent.getActivity(
      context,
      OPEN_REQUEST,
      launch,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  private fun stopAction() =
    action(R.string.timer_notification_stop, WorkoutTimerService.ACTION_STOP, STOP_REQUEST)

  private fun setProgress(builder: NotificationCompat.Builder, status: TimerStatus) {
    val base = status.chronometerBase
    when {
      status.paused -> builder.setContentText(context.getString(R.string.timer_notification_paused))
      status.state.phase == TimerPhase.Finished ->
        builder.setContentText(context.getString(R.string.timer_notification_hint))
      base == null -> builder.setContentText(context.getString(R.string.timer_notification_hint))
      status.state.phaseRemaining.isInfinite() ->
        builder
          .setContentText(context.getString(R.string.timer_notification_hint))
          .setUsesChronometer(true)
          .setChronometerCountDown(false)
          // The base is publishNow - totalElapsed. Adding the phase start (totalElapsed -
          // phaseElapsed) gives the wall instant the work began, excluding the opening countdown,
          // so the shade shows the same elapsed time as the screen without reading the clock.
          .setWhen(
            (base + (status.state.totalElapsed - status.state.phaseElapsed)).toEpochMilliseconds(),
          )
      else ->
        builder
          .setContentText(context.getString(R.string.timer_notification_hint))
          .setUsesChronometer(true)
          .setChronometerCountDown(true)
          // The base is now minus totalElapsed, so adding it to totalElapsed restores now.
          // Using phaseElapsed would end the countdown early by the time before this phase.
          .setWhen(
            (base + status.state.totalElapsed + status.state.phaseRemaining).toEpochMilliseconds(),
          )
    }
  }

  private fun addRunControls(builder: NotificationCompat.Builder, status: TimerStatus) {
    builder.addAction(
      action(
        if (status.paused) R.string.timer_notification_resume
        else R.string.timer_notification_pause,
        if (status.paused) WorkoutTimerService.ACTION_RESUME else WorkoutTimerService.ACTION_PAUSE,
        PAUSE_REQUEST,
      ),
    )
    builder.addAction(
      action(R.string.timer_notification_skip, WorkoutTimerService.ACTION_SKIP, SKIP_REQUEST),
    )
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

  companion object {
    @VisibleForTesting internal const val CHANNEL_ID = "workout_timer_v2"

    @VisibleForTesting internal const val LEGACY_CHANNEL_ID = "workout_timer"
    const val OPEN_REQUEST = 0
    const val PAUSE_REQUEST = 1
    const val SKIP_REQUEST = 2
    const val STOP_REQUEST = 3
  }
}
