package com.nullnumber1.aifit.core.speech

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import java.lang.ref.WeakReference
import java.util.IdentityHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * The one download controller shared by settings, summary, preview, run and check-in. The app graph
 * supplies one [SpeechModelManager], so whichever screen starts a download, leaving that screen
 * cannot cancel it and settings can cancel it.
 *
 * Once the application has called [install], a start schedules a platform user-initiated data
 * transfer job ([SpeechDownloadJobService]) so the transfer keeps running in the background. When
 * no scheduler is available (plain JVM tests) it falls back to an in-app coroutine in the caller's
 * scope.
 */
object SpeechDownloads {
  /** One job for the app: a second start while it is pending or running does nothing. */
  internal const val JOB_ID: Int = 4701

  internal const val CANCEL_ACTION: String = "com.nullnumber1.aifit.speech.CANCEL"

  /** Long-lived scope for screens that do not receive the graph's scope (check-in). */
  val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  private val lock = Any()
  private val jobs = IdentityHashMap<SpeechModelManager, Job>()

  /** The platform job's active download, which state alone cannot distinguish from a backoff. */
  private var runningAttempt: Job? = null

  /** Application context, held weakly so the process-wide object never owns an Activity. */
  private var contextRef: WeakReference<Context>? = null
  private val context: Context?
    get() = contextRef?.get()

  private var boundModels: SpeechModelManager? = null

  /** Gives the controller the application context needed to talk to the platform scheduler. */
  fun install(context: Context) {
    synchronized(lock) { contextRef = WeakReference(context.applicationContext) }
  }

  /**
   * Starts a download unless one is already running. A start after a network failure replaces the
   * job waiting for its backoff; a finished job clears only its own reference. Until the platform
   * runs the job, [models] shows that the download waits for a connection.
   */
  fun start(models: SpeechModelManager, scope: CoroutineScope) {
    synchronized(lock) {
      if (jobs[models]?.isActive == true || runningAttempt?.isActive == true) return
      boundModels = models
      if (scheduleLocked(models)) {
        models.waitForConnection()
        return
      }
    }
    launchInApp(models, scope)
  }

  /** In a new process, shows a download that the scheduler still holds as waiting. */
  internal fun restore(appContext: Context, models: SpeechModelManager) {
    val scheduler = appContext.getSystemService(JobScheduler::class.java)
    if (scheduler?.getPendingJob(JOB_ID) != null) models.waitForConnection()
  }

  /**
   * Tracks the job service's active attempt so a start cannot interrupt it. When the platform stops
   * the attempt and keeps the job for a later run, [models] waits for a connection again.
   */
  internal fun trackAttempt(models: SpeechModelManager, attempt: Job) {
    synchronized(lock) {
      runningAttempt = attempt
      attempt.invokeOnCompletion { cause ->
        synchronized(lock) {
          if (runningAttempt === attempt) {
            runningAttempt = null
            val keptJob = schedulerLocked()?.getPendingJob(JOB_ID)
            if (cause is CancellationException && keptJob != null) models.waitForConnection()
          }
        }
      }
    }
  }

  /**
   * Cancels the running or waiting download, if any; safe to call when nothing is downloading. The
   * attempt ends at once, so a start right after it is not taken for a repeated one.
   */
  fun cancel(models: SpeechModelManager) {
    synchronized(lock) {
      jobs.remove(models)?.cancel()
      val owner = boundModels
      if (owner == null || owner === models) {
        boundModels = null
        schedulerLocked()?.cancel(JOB_ID)
        runningAttempt?.cancel()
        models.stopWaiting()
      }
    }
  }

  /** The Cancel action of the job notification, where no manager instance is at hand. */
  internal fun cancelJob(appContext: Context) {
    appContext.getSystemService(JobScheduler::class.java)?.cancel(JOB_ID)
  }

  /** The manager that started the platform job, also after a process restart when it is gone. */
  internal fun models(appContext: Context): SpeechModelManager? =
    synchronized(lock) { boundModels }
      ?: (appContext.applicationContext as? SpeechModelOwner)?.speechModels

  /** Bytes still to fetch, used for the job's network estimate. */
  internal fun remainingBytes(state: SpeechModelState): Long =
    when (state) {
      is SpeechModelState.NotInstalled -> state.downloadBytes
      is SpeechModelState.WaitingForConnection -> state.downloadBytes
      is SpeechModelState.Downloading ->
        (state.totalBytes - state.downloadedBytes).coerceAtLeast(0L)
      is SpeechModelState.Installing -> 0L
      is SpeechModelState.Ready -> 0L
      is SpeechModelState.Failed -> state.downloadBytes
    }

  private fun scheduleLocked(models: SpeechModelManager): Boolean {
    val appContext = context ?: return false
    val scheduler = appContext.getSystemService(JobScheduler::class.java)
    return scheduler != null && schedule(models, appContext, scheduler)
  }

  private fun schedule(
    models: SpeechModelManager,
    appContext: Context,
    scheduler: JobScheduler,
  ): Boolean {
    val state = models.state.value
    if (state is SpeechModelState.Ready) return true
    val pending = scheduler.getPendingJob(JOB_ID)
    // After Failed(Network) the platform keeps the job for its backoff; a start replaces it with
    // an immediate attempt that still requires a network.
    val replacing =
      pending != null &&
        state is SpeechModelState.Failed &&
        state.reason == SpeechModelFailure.Network
    return when {
      pending != null && !replacing -> true
      else -> {
        if (replacing) scheduler.cancel(JOB_ID)
        val job =
          JobInfo.Builder(JOB_ID, ComponentName(appContext, SpeechDownloadJobService::class.java))
            .setUserInitiated(true)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setEstimatedNetworkBytes(remainingBytes(state), 0L)
            .build()
        scheduler.schedule(job) == JobScheduler.RESULT_SUCCESS
      }
    }
  }

  private fun schedulerLocked(): JobScheduler? = context?.getSystemService(JobScheduler::class.java)

  private fun launchInApp(models: SpeechModelManager, scope: CoroutineScope) {
    synchronized(lock) {
      if (jobs[models]?.isActive == true) return
      val next = scope.launch(start = CoroutineStart.LAZY) { models.download() }
      jobs[models] = next
      next.invokeOnCompletion {
        synchronized(lock) { if (jobs[models] === next) jobs.remove(models) }
      }
      next.start()
    }
  }

  /** Isolates the process-wide state between tests. */
  internal fun resetForTests() {
    synchronized(lock) {
      schedulerLocked()?.cancel(JOB_ID)
      val pending = jobs.values.toList()
      jobs.clear()
      pending.forEach { it.cancel() }
      contextRef = null
      boundModels = null
      runningAttempt = null
    }
  }
}
