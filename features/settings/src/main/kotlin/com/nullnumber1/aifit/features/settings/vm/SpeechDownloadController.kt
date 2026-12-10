package com.nullnumber1.aifit.features.settings.vm

import com.nullnumber1.aifit.core.speech.SpeechModelManager
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Holds the download job outside ViewModels, so leaving the screen cannot strand a running job. */
@Inject
@SingleIn(AppScope::class)
class SpeechDownloadController(
  private val speechModels: SpeechModelManager,
  private val appScope: CoroutineScope,
) {
  private val lock = Any()
  private var job: Job? = null

  /**
   * Repeated starts are ignored. A finished job clears only its own reference, so a job that ends
   * on another thread never drops the reference to a newer one.
   */
  fun start() {
    synchronized(lock) {
      if (job?.isActive == true) return
      val next = appScope.launch(start = CoroutineStart.LAZY) { speechModels.download() }
      job = next
      next.invokeOnCompletion { synchronized(lock) { if (job === next) job = null } }
      next.start()
    }
  }

  fun cancel() {
    synchronized(lock) {
      job?.cancel()
      job = null
    }
  }
}
