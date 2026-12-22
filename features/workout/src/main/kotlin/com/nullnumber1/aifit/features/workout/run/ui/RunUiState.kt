package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.nullnumber1.aifit.features.workout.model.BlockUi
import kotlin.time.Duration

/** Phase of a workout run. Each phase has its own screen background (DESIGN.md). */
enum class RunPhase {
  Ready,
  Countdown,
  Work,
  Rest,
  Finished,
}

/**
 * Clock of the current phase; [round] and [totalRounds] are one-based when present. [remaining]
 * holds elapsed time instead when [countUp] is true (For Time work phase, F7).
 */
@Immutable
data class TimerUi(
  val phase: RunPhase,
  val remaining: Duration,
  val progress: Float,
  val round: Int?,
  val totalRounds: Int?,
  val paused: Boolean,
  val countUp: Boolean = false,
)

/** Foreground and background roles of one timer phase; both come from the current scheme. */
@Immutable data class PhaseColors(val container: Color, val content: Color)

/** Immutable state of the run screen (F7); the host owns the timer and handles every callback. */
@Immutable
data class RunUiState(
  val title: String,
  /** Zero-based, as in the workout facts. */
  val blockIndex: Int,
  val blockCount: Int,
  val block: BlockUi,
  val timer: TimerUi?,
  /** Whole workout left in minutes, rounding up; null when there is nothing left to show. */
  val remainingMinutes: Int?,
  /** Whether the current block's format has a clock; only then the play control is offered. */
  val timerAvailable: Boolean,
  val roundsCounted: Int,
  val canCountRounds: Boolean,
  val canFinishEarly: Boolean,
  val isLastBlock: Boolean,
  /** True when every block is done: the screen only offers Finish and shows no live run data. */
  val isFinished: Boolean = false,
  /** Zero-based position in [block]'s items; null when the block has no step-by-step position. */
  val itemIndex: Int? = null,
  /** Catalog technique is available for the current exercise (F12); never for a NewExercise. */
  val techniqueAvailable: Boolean = false,
  /**
   * Planned rest of the current item in seconds; null when the block has no Rest action. Zero means
   * the exercise is prescribed without rest, so the control stays visible but disabled (F8).
   */
  val restSec: Int? = null,
  /** With the stored [title] it decides whether the headline is the localized free run. */
  val isRunSession: Boolean = false,
)

/**
 * Loading and error states wrap the ready run state so the screen owns all of its presentations.
 */
sealed interface RunScreenState {
  data object Loading : RunScreenState

  data class Error(val message: String) : RunScreenState

  data class Ready(val run: RunUiState) : RunScreenState
}
