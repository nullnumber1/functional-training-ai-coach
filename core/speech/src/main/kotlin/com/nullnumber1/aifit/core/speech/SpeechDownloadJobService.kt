package com.nullnumber1.aifit.core.speech

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobParameters
import android.app.job.JobService
import android.content.Intent
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Runs the single speech model download as a user-initiated data transfer job. The platform keeps
 * the process alive for the transfer, shows [setNotification] in the shade and the task manager,
 * and retries the job when a network failure asks for it.
 */
class SpeechDownloadJobService : JobService() {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private var running: Job? = null

  override fun onCreate() {
    super.onCreate()
    createChannel()
  }

  override fun onStartJob(params: JobParameters): Boolean {
    val models = SpeechDownloads.models(this)
    if (models == null || models.state.value is SpeechModelState.Ready) return false
    updateEstimatedNetworkBytes(params, SpeechDownloads.remainingBytes(models.state.value), 0L)
    // The platform runs a user-initiated job even when POST_NOTIFICATIONS is denied, so the
    // service never blocks the download on the permission; at worst the notification is hidden.
    setNotification(
      params,
      NOTIFICATION_ID,
      notification(display(models.state.value)),
      JobService.JOB_END_NOTIFICATION_POLICY_REMOVE,
    )
    running =
      runDownload(
        models = models,
        scope = scope,
        notify = { value, policy -> setNotification(params, NOTIFICATION_ID, value, policy) },
        finish = { reschedule -> jobFinished(params, reschedule) },
      )
    return true
  }

  /**
   * A system stop (network loss, thermal pressure) is retried and the manager resumes from its
   * partial files. A user cancel needs no flag: it goes through `JobScheduler.cancel`, and the
   * platform ignores the return value for a job stopped that way
   * (https://developer.android.com/reference/android/app/job/JobScheduler#cancel(int)).
   */
  override fun onStopJob(params: JobParameters): Boolean {
    running?.cancel()
    running = null
    return true
  }

  override fun onDestroy() {
    scope.cancel()
    super.onDestroy()
  }

  /**
   * Runs one download and reports its outcome through [notify] and [finish]. Kept separate from
   * [onStartJob] because a [JobParameters] cannot be built outside the platform.
   */
  internal fun runDownload(
    models: SpeechModelManager,
    scope: CoroutineScope,
    notify: (Notification, Int) -> Unit,
    finish: (Boolean) -> Unit,
  ): Job {
    val run = scope.launch {
      val watcher = watch(this, models, notify)
      val state =
        try {
          awaitOutcome(models)
        } finally {
          watcher.cancel()
        }
      if (!isActive) return@launch
      when (state) {
        is SpeechModelState.Ready -> finish(false)
        is SpeechModelState.Failed -> {
          notify(failureNotification(), JobService.JOB_END_NOTIFICATION_POLICY_DETACH)
          finish(state.reason == SpeechModelFailure.Network)
        }
        else -> finish(false)
      }
    }
    SpeechDownloads.trackAttempt(models, run)
    return run
  }

  /**
   * [SpeechModelManager.download] returns at once when another caller already owns the transfer;
   * the job then waits for that transfer's outcome instead of ending its notification early.
   */
  private suspend fun awaitOutcome(models: SpeechModelManager): SpeechModelState {
    models.download()
    val state = models.state.value
    return if (state is SpeechModelState.Downloading || state is SpeechModelState.Installing) {
      models.state.first {
        it !is SpeechModelState.Downloading && it !is SpeechModelState.Installing
      }
    } else {
      state
    }
  }

  private fun watch(
    scope: CoroutineScope,
    models: SpeechModelManager,
    notify: (Notification, Int) -> Unit,
  ): Job = scope.launch {
    models.state
      .map { state -> display(state) }
      .distinctUntilChanged()
      .collect { value ->
        if (value != SpeechDownloadDisplay.Ready && value != SpeechDownloadDisplay.Failed) {
          notify(notification(value), JobService.JOB_END_NOTIFICATION_POLICY_REMOVE)
        }
      }
  }

  private fun createChannel() {
    val manager = getSystemService(NotificationManager::class.java) ?: return
    val channel =
      NotificationChannel(
        CHANNEL_ID,
        getString(R.string.speech_download_channel),
        NotificationManager.IMPORTANCE_LOW,
      )
    channel.setSound(null, null)
    channel.enableVibration(false)
    manager.createNotificationChannel(channel)
  }

  private fun notification(value: SpeechDownloadDisplay): Notification {
    val builder =
      NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.stat_sys_download)
        .setContentTitle(getString(R.string.speech_download_title))
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setCategory(Notification.CATEGORY_PROGRESS)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .addAction(0, getString(R.string.speech_download_cancel), cancelIntent())
    when (value) {
      is SpeechDownloadDisplay.Progress -> {
        builder.setContentText(getString(R.string.speech_download_downloading))
        builder.setProgress(PROGRESS_MAX, value.percent, false)
      }
      SpeechDownloadDisplay.Installing -> {
        builder.setContentText(getString(R.string.speech_download_installing))
        builder.setProgress(0, 0, true)
      }
      SpeechDownloadDisplay.Failed,
      SpeechDownloadDisplay.Idle -> {
        builder.setContentText(getString(R.string.speech_download_downloading))
        builder.setProgress(0, 0, true)
      }
      SpeechDownloadDisplay.Ready -> Unit
    }
    return builder.build()
  }

  private fun failureNotification(): Notification =
    NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(android.R.drawable.stat_sys_warning)
      .setContentTitle(getString(R.string.speech_download_title))
      .setContentText(getString(R.string.speech_download_failed))
      .setOngoing(false)
      .setOnlyAlertOnce(true)
      .setAutoCancel(true)
      .setCategory(Notification.CATEGORY_ERROR)
      .build()

  private fun cancelIntent(): PendingIntent =
    PendingIntent.getBroadcast(
      this,
      CANCEL_REQUEST,
      Intent(this, SpeechDownloadCancelReceiver::class.java)
        .setAction(SpeechDownloads.CANCEL_ACTION),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

  private fun display(state: SpeechModelState): SpeechDownloadDisplay =
    when (state) {
      is SpeechModelState.Downloading ->
        SpeechDownloadDisplay.Progress(percent(state.downloadedBytes, state.totalBytes))
      is SpeechModelState.Installing -> SpeechDownloadDisplay.Installing
      is SpeechModelState.Failed -> SpeechDownloadDisplay.Failed
      is SpeechModelState.Ready -> SpeechDownloadDisplay.Ready
      is SpeechModelState.WaitingForConnection,
      is SpeechModelState.NotInstalled -> SpeechDownloadDisplay.Idle
    }

  private fun percent(downloaded: Long, total: Long): Int =
    if (total <= 0L) 0 else ((downloaded * PROGRESS_MAX) / total).toInt().coerceIn(0, PROGRESS_MAX)

  private sealed interface SpeechDownloadDisplay {
    data class Progress(val percent: Int) : SpeechDownloadDisplay

    data object Installing : SpeechDownloadDisplay

    data object Failed : SpeechDownloadDisplay

    data object Ready : SpeechDownloadDisplay

    data object Idle : SpeechDownloadDisplay
  }

  companion object {
    internal const val CHANNEL_ID = "speech_model_download"
    internal const val NOTIFICATION_ID = 1402

    private const val CANCEL_REQUEST = 1
    private const val PROGRESS_MAX = 100
  }
}
