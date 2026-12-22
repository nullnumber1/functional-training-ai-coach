package com.nullnumber1.aifit.core.speech

import kotlinx.coroutines.flow.StateFlow

/** Where the speech model is in its download-install-delete life (F11, F14). */
sealed interface SpeechModelState {
  /** Nothing on disk; [downloadBytes] is the remaining size shown before the download. */
  data class NotInstalled(val downloadBytes: Long) : SpeechModelState

  /**
   * A download is requested, but its job has not started: it needs a connection. [downloadBytes] is
   * the remaining size.
   */
  data class WaitingForConnection(val downloadBytes: Long) : SpeechModelState

  data class Downloading(val downloadedBytes: Long, val totalBytes: Long) : SpeechModelState

  /** All files are verified and the model is being installed. */
  data object Installing : SpeechModelState

  data class Ready(val diskBytes: Long) : SpeechModelState

  /**
   * The last attempt failed and left nothing half-installed. A write-time failure starts over; a
   * pre-download space failure sets [bytesToFree] and keeps the temporary directory so a retry
   * resumes from the verified and partial files.
   */
  data class Failed(
    val reason: SpeechModelFailure,
    val downloadBytes: Long,
    val bytesToFree: Long? = null,
  ) : SpeechModelState
}

enum class SpeechModelFailure {
  Network,
  Checksum,
  Storage,
}

/** Downloads, installs and deletes [SpeechModel.GigaAmV4]. One instance per app. */
interface SpeechModelManager {
  val state: StateFlow<SpeechModelState>

  /**
   * Downloads and installs the model, suspending until [state] is [SpeechModelState.Ready] or
   * [SpeechModelState.Failed]. A call while downloading, installing or ready does nothing.
   * Cancelling the caller stops the download and returns to [SpeechModelState.NotInstalled].
   */
  suspend fun download()

  /**
   * Shows a scheduled download as [SpeechModelState.WaitingForConnection] until [download] starts.
   * Does nothing while downloading, installing or ready.
   */
  fun waitForConnection() = Unit

  /** Ends [SpeechModelState.WaitingForConnection] with [SpeechModelState.NotInstalled]. */
  fun stopWaiting() = Unit

  /**
   * Removes the installed model and any partial download; ends in [SpeechModelState.NotInstalled].
   */
  suspend fun delete()
}
