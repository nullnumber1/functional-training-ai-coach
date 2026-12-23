package com.nullnumber1.aifit.features.workout.preview

import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.ai.usecase.ReworkOutcome
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.features.workout.model.BlockUi

/** Why reworking a plan failed; each kind has an actionable message under the feedback field. */
enum class ReworkErrorKind {
  NotConfigured,
  Offline,
  Timeout,
  Unauthorized,
  RateLimited,
  Rejected,
  Server,
  InvalidAnswer,
  CatalogUnavailable,
  NothingToRework,
}

/** Immutable state of the workout preview; every event is handled by the host. */
sealed interface PreviewUiState {
  data object Loading : PreviewUiState

  data object NotFound : PreviewUiState

  data class Content(
    val title: String,
    val rationale: String,
    val estimatedMinutes: Int,
    val blocks: List<BlockUi>,
    /** Follows the text of the feedback field for readers of the state; the field owns the text. */
    val feedback: String,
    val reworking: Boolean,
    val reworkError: ReworkErrorKind?,
    val confirmError: Boolean = false,
    /** With the stored title it decides whether the headline is the localized free run. */
    val isRunSession: Boolean = false,
    val dictationButton: DictationButtonState = DictationButtonState.Idle,
    val modelDownloadMb: Pair<Int, Int>? = null,
    val modelWaiting: Boolean = false,
    val modelDownloadDialog: Boolean = false,
    /** The run has started: the plan is read-only here and the primary action continues it. */
    val inProgress: Boolean = false,
    /** Another workout is in progress: the plan is shown, but it cannot be started yet (F7). */
    val startBlocked: Boolean = false,
  ) : PreviewUiState
}

/** One-shot dictation messages the Route shows as a snackbar (F11). */
enum class PreviewMessage {
  Microphone,
  /** The system will not ask for the microphone again; the message offers app settings. */
  MicrophonePermanentlyDenied,
  NoSpeech,
  RecognitionFailed,
  ModelDownloadFailed,
  /** The plan changed before an edit was saved, so the edit was rejected without a write. */
  EditRejected,
}

/** The preview and the run report rework failures with the same kinds (F6). */
internal fun ReworkOutcome.toReworkError(): ReworkErrorKind =
  when (this) {
    ReworkOutcome.Reworked -> error("no error after a successful rework")
    ReworkOutcome.NotConfigured -> ReworkErrorKind.NotConfigured
    ReworkOutcome.NothingToRework -> ReworkErrorKind.NothingToRework
    is ReworkOutcome.Failed -> kind.toReworkError()
  }

private fun AiFailureKind.toReworkError(): ReworkErrorKind =
  when (this) {
    AiFailureKind.NotConfigured -> ReworkErrorKind.NotConfigured
    AiFailureKind.Offline -> ReworkErrorKind.Offline
    AiFailureKind.Timeout -> ReworkErrorKind.Timeout
    AiFailureKind.Unauthorized -> ReworkErrorKind.Unauthorized
    AiFailureKind.RateLimited -> ReworkErrorKind.RateLimited
    AiFailureKind.Rejected -> ReworkErrorKind.Rejected
    AiFailureKind.Server -> ReworkErrorKind.Server
    AiFailureKind.InvalidAnswer -> ReworkErrorKind.InvalidAnswer
    AiFailureKind.CatalogUnavailable -> ReworkErrorKind.CatalogUnavailable
  }
