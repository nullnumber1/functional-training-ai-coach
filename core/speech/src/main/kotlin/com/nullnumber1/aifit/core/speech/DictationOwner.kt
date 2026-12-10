package com.nullnumber1.aifit.core.speech

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** What one screen sees of the shared [Dictation]. */
sealed interface DictationView {
  /** Shared dictation is idle: the microphone is free. */
  data object Free : DictationView

  /** Another screen holds the microphone or has not consumed its result yet. */
  data object Foreign : DictationView

  /** This screen started the dictation that is currently published. */
  data class Own(val state: DictationState) : DictationView
}

/** One screen's claim on the shared [Dictation]: it reacts only to the dictation it started. */
class DictationOwner(private val dictation: Dictation) {
  private var owns = false

  /**
   * Own state while this screen dictates; [DictationView.Free] or [DictationView.Foreign]
   * otherwise. Collected on the main thread by one screen.
   */
  val state: Flow<DictationView> =
    dictation.state.map { value ->
      when {
        owns && value !is DictationState.Idle -> DictationView.Own(value)
        owns -> {
          // Somebody else reset the shared dictation while we still owned it.
          owns = false
          DictationView.Free
        }
        value is DictationState.Idle -> DictationView.Free
        else -> DictationView.Foreign
      }
    }

  /**
   * Claims the microphone before starting, so a synchronous failure from [Dictation.start] is ours.
   */
  fun start() {
    if (dictation.state.value !is DictationState.Idle) return
    owns = true
    dictation.start()
  }

  /** Stops only a recording this screen started. */
  fun stop() {
    if (owns) dictation.stop()
  }

  /** Acknowledges our recognized text or failure and frees the microphone. */
  fun consume() {
    if (!owns) return
    owns = false
    dictation.reset()
  }

  /** Drops our recording on screen teardown or an explicit rework; never touches a foreign one. */
  fun release() {
    if (!owns) return
    owns = false
    dictation.cancel()
  }
}
