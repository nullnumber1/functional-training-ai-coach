package com.nullnumber1.aifit.features.checkin.today

import com.nullnumber1.aifit.core.ai.structured.WorkoutStreamProgress
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.features.checkin.generation.GenerationErrorKind

/** One line of the next workout preview, using the labels from `:core:ui`. */
data class BlockLine(val kind: BlockKind, val format: BlockFormat, val itemCount: Int)

/** Presentation model of the generated workout; logic stays in the host, not in the screen. */
data class NextWorkoutUi(
  val id: String,
  val title: String,
  val estimatedMinutes: Int,
  val blocks: List<BlockLine>,
  val inProgress: Boolean,
)

/** Part of the day that picks the greeting on Today. */
enum class DayPart {
  Morning,
  Afternoon,
  Evening;

  companion object {
    private const val AFTERNOON_HOUR = 12
    private const val EVENING_HOUR = 18
    private const val NIGHT_END_HOUR = 5

    /** Night hours greet as evening: nobody wants "Good morning" at 2 a.m. */
    fun at(hour: Int): DayPart =
      when {
        hour < NIGHT_END_HOUR -> Evening
        hour < AFTERNOON_HOUR -> Morning
        hour < EVENING_HOUR -> Afternoon
        else -> Evening
      }
  }
}

/** Immutable state of the Today screen (F9). The host owns generation and supplies callbacks. */
sealed interface TodayUiState {
  data object Loading : TodayUiState

  /** Reading settings or workouts failed; there is nothing to show until a retry succeeds. */
  data object Error : TodayUiState

  /** The AI provider has no base URL, model or key yet (F1). */
  data object NeedsSetup : TodayUiState

  data class Ready(
    val next: NextWorkoutUi?,
    val daysSinceLast: Int?,
    val generating: Boolean,
    val error: GenerationErrorKind?,
    val dayPart: DayPart = DayPart.Morning,
    /** True once a long request switches its caption, so the wait does not look like a freeze. */
    val lateGenerating: Boolean = false,
    val generationProgress: WorkoutStreamProgress? = null,
    val generationElapsedSeconds: Int? = null,
  ) : TodayUiState
}
