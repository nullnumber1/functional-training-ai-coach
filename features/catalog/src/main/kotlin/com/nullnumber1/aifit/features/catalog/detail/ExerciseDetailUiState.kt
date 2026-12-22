package com.nullnumber1.aifit.features.catalog.detail

import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.ExerciseLevel
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.Source
import java.time.LocalDate

/** Presentation model of one catalog entry (F12); image paths point into the APK assets. */
data class ExerciseDetailUi(
  val id: String,
  val name: String,
  val pattern: MovementPattern,
  val equipment: List<Equipment>,
  val muscles: List<String>,
  val instructions: List<String>,
  val images: List<String>,
  val custom: Boolean,
  /** Null for custom and handwritten entries: the row is omitted from the detail screen. */
  val level: ExerciseLevel? = null,
  /** English caption under the localized name; null when there is no translation. */
  val nameEnglish: String? = null,
  /** Attribution shown under localized steps only. */
  val source: Source? = null,
)

/**
 * One done set of a past session, in planned order. Weight alone is not a fact: at least one of
 * [reps], [timeSec] or [distanceM] is present. A run carries [distanceM] and optionally [timeSec];
 * a hold carries [timeSec]; a bodyweight set carries [reps].
 */
data class SetFact(
  val kg: Double?,
  val reps: Int?,
  val timeSec: Int? = null,
  val distanceM: Double? = null,
)

/** One point of the best-weight chart; the axis caption is built where the UI locale is known. */
data class WeightPoint(val date: LocalDate, val kg: Float)

/**
 * One past session: its date, the title of the workout it belongs to and the done sets of this
 * exercise. [workoutTitle] is the stored title of the plan; the row resolves it with
 * [isRunSession], so that a free run reads in the app language.
 */
data class SessionFacts(
  val date: LocalDate,
  val sets: List<SetFact>,
  val workoutTitle: String = "",
  val isRunSession: Boolean = false,
)

/** Immutable state of the exercise detail screen; the host supplies it and handles `onBack`. */
sealed interface ExerciseDetailUiState {
  data object Loading : ExerciseDetailUiState

  /** The entry is not in the catalog: a valid empty result, as opposed to a failed load. */
  data object NotFound : ExerciseDetailUiState

  /** Reading the exercise failed; the host's retry restarts the reading flow. */
  data object Error : ExerciseDetailUiState

  /**
   * [topKg] is oldest first; [lastSessions] is newest first, holds at most five sessions, and keeps
   * the date of a session even when it has no facts. [sessionCount] counts every logged session,
   * including those beyond that list.
   */
  data class Content(
    val exercise: ExerciseDetailUi,
    val topKg: List<WeightPoint>,
    val lastSessions: List<SessionFacts>,
    val sessionCount: Int,
  ) : ExerciseDetailUiState
}
