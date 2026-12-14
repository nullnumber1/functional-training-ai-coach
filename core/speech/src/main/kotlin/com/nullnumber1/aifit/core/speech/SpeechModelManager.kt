package com.nullnumber1.aifit.core.speech

import kotlinx.coroutines.flow.StateFlow

/** Where the speech model is in its download-install-delete life (F11, F14). */
sealed interface SpeechModelState {
  /** Nothing on disk; [downloadBytes] is the remaining size shown before the download. */
  data class NotInstalled(val downloadBytes: Long) : SpeechModelState

  data class Downloading(val downloadedBytes: Long, val totalBytes: Long) : SpeechModelState

  /** All files are verified and the model is being installed. */
  data object Installing : SpeechModelState

  data class Ready(val diskBytes: Long) : SpeechModelState

  /**
   * The last attempt failed and left nothing half-installed; a new download starts over.
   * [bytesToFree] is set only when a pre-download space check found the filesystem too full; the
   * temporary directory is kept so a retry resumes from the verified and partial files.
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
   * Removes the installed model and any partial download; ends in [SpeechModelState.NotInstalled].
   */
  suspend fun delete()
}
