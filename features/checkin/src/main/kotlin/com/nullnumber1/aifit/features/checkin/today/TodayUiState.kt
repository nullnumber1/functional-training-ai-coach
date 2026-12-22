package com.nullnumber1.aifit.features.checkin.today

import com.nullnumber1.aifit.core.ai.structured.WorkoutStreamProgress
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.features.checkin.generation.GenerationErrorKind
import java.time.LocalDate

/** One line of the next workout preview, using the labels from `:core:ui`. */
data class BlockLine(val kind: BlockKind, val format: BlockFormat, val itemCount: Int)

/** Presentation model of the generated workout; logic stays in the host, not in the screen. */
data class NextWorkoutUi(
  val id: String,
  val title: String,
  val estimatedMinutes: Int,
  val blocks: List<BlockLine>,
  val inProgress: Boolean,
  /** With the stored [title] it decides whether the headline is the localized free run. */
  val isRunSession: Boolean = false,
  /**
   * Local start date when an in-progress session began on an earlier day; null for today's plan.
   * The screen renders it beside the "Unfinished workout" heading in the existing short format.
   */
  val unfinishedStart: LocalDate? = null,
)

/**
 * Draft of the run place sheet (F18). Only places with a running route or a treadmill are offered;
 * the preselection follows the same rule as a check-in.
 */
data class RunPlacesUi(
  val places: List<Place>,
  val selectedId: String?,
  val noPlace: Boolean = false,
  /** The options read failed; the sheet offers a retry and the place settings. */
  val failed: Boolean = false,
  /** Saving the session failed; the draft stays so the owner can retry. */
  val saveFailed: Boolean = false,
  val starting: Boolean = false,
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
    /** Non-null while the run place sheet is open; never replaces the ready workout underneath. */
    val runPlaces: RunPlacesUi? = null,
    /** False while another workout is in progress: only one session can be active (F7, F18). */
    val runAvailable: Boolean = next?.inProgress != true,
  ) : TodayUiState
}
