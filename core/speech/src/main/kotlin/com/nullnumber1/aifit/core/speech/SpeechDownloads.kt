package com.nullnumber1.aifit.core.speech

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import java.lang.ref.WeakReference
import java.util.IdentityHashMap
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

  /** Application context, held weakly so the process-wide object never owns an Activity. */
  private var contextRef: WeakReference<Context>? = null
  private val context: Context?
    get() = contextRef?.get()

  private var boundModels: SpeechModelManager? = null
  private var cancelledByUser = false

  /** Gives the controller the application context needed to talk to the platform scheduler. */
  fun install(context: Context) {
    synchronized(lock) { contextRef = WeakReference(context.applicationContext) }
  }

  /** Repeated starts are ignored. A finished job clears only its own reference. */
  fun start(models: SpeechModelManager, scope: CoroutineScope) {
    synchronized(lock) {
      if (jobs[models]?.isActive == true) return
      boundModels = models
      if (scheduleLocked(models)) return
    }
    launchInApp(models, scope)
  }

  /** Cancels the running download, if any; safe to call when nothing is downloading. */
  fun cancel(models: SpeechModelManager) {
    synchronized(lock) {
      cancelledByUser = true
      jobs.remove(models)?.cancel()
      val owner = boundModels
      if (owner == null || owner === models) {
        boundModels = null
        schedulerLocked()?.cancel(JOB_ID)
      }
    }
  }

  /** The Cancel action of the job notification, where no manager instance is at hand. */
  internal fun cancelJob(appContext: Context) {
    synchronized(lock) { cancelledByUser = true }
    appContext.getSystemService(JobScheduler::class.java)?.cancel(JOB_ID)
  }

  /** The manager that started the platform job, also after a process restart when it is gone. */
  internal fun models(appContext: Context): SpeechModelManager? =
    synchronized(lock) { boundModels }
      ?: (appContext.applicationContext as? SpeechModelOwner)?.speechModels

  /** A new platform job starts: a cancel from an earlier one no longer applies. */
  internal fun beginJob() {
    synchronized(lock) { cancelledByUser = false }
  }

  internal fun wasCancelledByUser(): Boolean = synchronized(lock) { cancelledByUser }

  /** Bytes still to fetch, used for the job's network estimate. */
  internal fun remainingBytes(state: SpeechModelState): Long =
    when (state) {
      is SpeechModelState.NotInstalled -> state.downloadBytes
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
  ): Boolean =
    when {
      scheduler.getPendingJob(JOB_ID) != null -> true
      models.state.value is SpeechModelState.Ready -> true
      else -> {
        val job =
          JobInfo.Builder(JOB_ID, ComponentName(appContext, SpeechDownloadJobService::class.java))
            .setUserInitiated(true)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setEstimatedNetworkBytes(remainingBytes(models.state.value), 0L)
            .build()
        scheduler.schedule(job) == JobScheduler.RESULT_SUCCESS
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
      cancelledByUser = false
    }
  }
}
