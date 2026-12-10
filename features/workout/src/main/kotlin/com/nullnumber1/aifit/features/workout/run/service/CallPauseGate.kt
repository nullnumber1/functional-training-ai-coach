package com.nullnumber1.aifit.features.workout.run.service

/** What a phone mode change asks the timer service to do. */
internal enum class CallAction {
  None,
  Pause,
  Resume,
}

/**
 * Decides when a call pauses the timer and when the timer continues after the call.
 *
 * The only state kept is the "paused by call" flag; applying a [CallAction] is the caller's job.
 * Audio modes are passed as plain [Int] values so the gate has no Android dependency. A manual
 * continuation or a stopped timer drops a pending resume, so a pause the user made themselves stays
 * a pause after the call.
 *
 * Thread confinement: this class has no synchronization. [onModeChanged] and [onStatus] must be
 * called from the same dispatcher as the timer runtime, including reading the paused status passed
 * to them. Otherwise a status observed before a pause is applied could clear a flag raised by that
 * very pause.
 */
internal class CallPauseGate(
  private val callModes: Set<Int>,
  private val normalMode: Int,
) {
  private var pausedByCall = false

  fun onModeChanged(mode: Int, paused: Boolean): CallAction =
    when {
      mode in callModes && !paused -> {
        pausedByCall = true
        CallAction.Pause
      }
      mode == normalMode && pausedByCall && paused -> {
        pausedByCall = false
        CallAction.Resume
      }
      else -> CallAction.None
    }

  /** A status that is not paused means the user resumed or the timer was stopped. */
  fun onStatus(paused: Boolean?) {
    if (paused != true) pausedByCall = false
  }
}
