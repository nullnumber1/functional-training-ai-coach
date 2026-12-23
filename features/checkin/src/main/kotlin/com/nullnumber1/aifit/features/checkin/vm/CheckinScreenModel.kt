package com.nullnumber1.aifit.features.checkin.vm

import com.nullnumber1.aifit.core.ai.structured.WorkoutStreamProgress
import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.features.checkin.CheckinUiState
import com.nullnumber1.aifit.features.checkin.generation.GenerationErrorKind

/**
 * Check-in screen state including the generation and dictation surfaces kept out of
 * [CheckinUiState]. The form itself is owned by `CheckinReducer`; this model only adds F4 progress
 * and failure and F11 dictation.
 */
data class CheckinScreenModel(
  val form: CheckinUiState = CheckinUiState(),
  /** A failed options read: the only way out is the retry on the error state. */
  val optionsError: Boolean = false,
  val generating: Boolean = false,
  val error: GenerationErrorKind? = null,
  /** Null when no dictation collaborator is supplied: the microphone is not shown. */
  val dictationButton: DictationButtonState? = null,
  val modelDownloadDialog: Boolean = false,
  /** Downloaded and total whole MB, shown under the note field while a model arrives. */
  val modelDownloadMb: Pair<Int, Int>? = null,
  val modelWaiting: Boolean = false,
  val lateGenerating: Boolean = false,
  val generationProgress: WorkoutStreamProgress? = null,
  val generationElapsedSeconds: Int? = null,
)

/** One-to-one mapping between the AI layer and the UI error kinds. */
internal fun AiFailureKind.toGenerationErrorKind(): GenerationErrorKind =
  when (this) {
    AiFailureKind.NotConfigured -> GenerationErrorKind.NotConfigured
    AiFailureKind.Offline -> GenerationErrorKind.Offline
    AiFailureKind.Timeout -> GenerationErrorKind.Timeout
    AiFailureKind.Unauthorized -> GenerationErrorKind.Unauthorized
    AiFailureKind.RateLimited -> GenerationErrorKind.RateLimited
    AiFailureKind.Rejected -> GenerationErrorKind.Rejected
    AiFailureKind.Server -> GenerationErrorKind.Server
    AiFailureKind.InvalidAnswer -> GenerationErrorKind.InvalidAnswer
    AiFailureKind.CatalogUnavailable -> GenerationErrorKind.CatalogUnavailable
  }
