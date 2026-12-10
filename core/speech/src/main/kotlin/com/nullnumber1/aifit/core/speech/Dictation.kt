package com.nullnumber1.aifit.core.speech

import kotlinx.coroutines.flow.StateFlow

/** One dictation from microphone to text (F11). */
sealed interface DictationState {
  data object Idle : DictationState

  data class Recording(val elapsedMs: Long) : DictationState

  data object Recognizing : DictationState

  /** Final text; the screen appends it to its field and calls [Dictation.reset]. */
  data class Recognized(val text: String) : DictationState

  data class Failed(val reason: DictationFailure) : DictationState
}

enum class DictationFailure {
  /** The model is not installed: offer the download with its size. */
  ModelMissing,
  /** No RECORD_AUDIO permission or the microphone is busy. */
  Microphone,
  Recognition,
  /** The recording held no speech; nothing to append. */
  NoSpeech,
}

/** Offline dictation on the installed [SpeechModel]. One instance per app: one microphone. */
interface Dictation {
  val state: StateFlow<DictationState>

  /** Starts recording from [DictationState.Idle]; ignored in any other state. */
  fun start()

  /** Stops recording and recognizes what was said; ignored unless recording. */
  fun stop()

  /** Drops the recording or the recognition in progress and returns to [DictationState.Idle]. */
  fun cancel()

  /**
   * Returns from [DictationState.Recognized] or [DictationState.Failed] to [DictationState.Idle].
   */
  fun reset()
}
