package com.nullnumber1.aifit.core.speech

import java.util.IdentityHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * The one download controller shared by settings, summary, preview, run and check-in. The app graph
 * supplies one [SpeechModelManager], so the job is keyed by the manager identity: whichever screen
 * starts a download, leaving that screen cannot cancel it and settings can cancel it.
 */
object SpeechDownloads {
  /** Long-lived scope for screens that do not receive the graph's scope (check-in). */
  val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  private val lock = Any()
  private val jobs = IdentityHashMap<SpeechModelManager, Job>()

  /** Repeated starts are ignored. A finished job clears only its own reference. */
  fun start(models: SpeechModelManager, scope: CoroutineScope) {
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

  /** Cancels the running download, if any; safe to call when nothing is downloading. */
  fun cancel(models: SpeechModelManager) {
    synchronized(lock) { jobs.remove(models)?.cancel() }
  }
}
