package com.nullnumber1.aifit.features.history.detail

import androidx.compose.runtime.Immutable
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.model.history.BodyArea
import com.nullnumber1.aifit.core.model.history.DoseField
import com.nullnumber1.aifit.core.model.history.EditSource
import com.nullnumber1.aifit.core.model.history.FollowUpTurn
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.ui.technique.BlockSheetTarget
import com.nullnumber1.aifit.core.ui.technique.TechniqueContent
import com.nullnumber1.aifit.features.history.PlaceLabel
import java.time.LocalDate
import java.time.LocalDateTime

/** One completed set's fact; core:ui turns its fields into dose chips (#236, #191). */
@Immutable
data class SetFact(
  val kg: Double?,
  val reps: Int?,
  val timeSec: Int?,
  /** Actual run distance in meters; null for strength sets. */
  val distanceM: Double? = null,
)

/** One planned item with its completed set facts, in `setIndex` order (F8, F13). */
data class DetailItemUi(
  val name: String,
  val item: Item,
  val sets: List<SetFact>,
  /** English catalog name shown under [name] only when a localized name differs from it. */
  val nameEnglish: String? = null,
  /**
   * Resolved technique of this item; its own name is enough for an exercise outside the catalog.
   */
  val technique: TechniqueContent = nameOnlyTechnique(name),
)

/** One block of the stored plan together with its fact and outcome (F13). */
data class DetailBlockUi(
  val kind: BlockKind,
  val format: BlockFormat,
  val timer: TimerSpec,
  val items: List<DetailItemUi>,
  /** Result of the block's metcon, captioned by core:ui instead of a pre-glued string. */
  val metconResult: MetconResult?,
  val rating: BlockRating?,
  val completed: Boolean,
)

/** Technique of an exercise known only by its shown name: no steps and no images (#443). */
internal fun nameOnlyTechnique(name: String): TechniqueContent =
  TechniqueContent(name, emptyList(), emptyList())

/**
 * One structural part of an edit. Names are resolved from the catalog by the mapper; units are
 * resolved from core:ui by the screen. No value carries a pre-glued before/after string (F6).
 *
 * Every exercise name carries the technique its sheet opens and the note of the item version on
 * that side of the change, resolved like a block item row (#443). The defaults keep a name-only
 * sheet for previews that pass just a name.
 */
sealed interface EditChangeUi {
  data class ExerciseSwapped(
    val from: String,
    val to: String,
    val fromTechnique: TechniqueContent = nameOnlyTechnique(from),
    val toTechnique: TechniqueContent = nameOnlyTechnique(to),
    val fromNote: String? = null,
    val toNote: String? = null,
  ) : EditChangeUi

  data class DoseChanged(
    val exercise: String,
    val field: DoseField,
    val from: Int?,
    val to: Int?,
    val technique: TechniqueContent = nameOnlyTechnique(exercise),
    val note: String? = null,
  ) : EditChangeUi

  data class LoadChanged(
    val exercise: String,
    val from: Load?,
    val to: Load?,
    val technique: TechniqueContent = nameOnlyTechnique(exercise),
    val note: String? = null,
  ) : EditChangeUi

  data class ItemAdded(
    val exercise: String,
    val technique: TechniqueContent = nameOnlyTechnique(exercise),
    val note: String? = null,
  ) : EditChangeUi

  data class ItemRemoved(
    val exercise: String,
    val technique: TechniqueContent = nameOnlyTechnique(exercise),
    val note: String? = null,
  ) : EditChangeUi

  data class ItemChanged(
    val exercise: String,
    val technique: TechniqueContent = nameOnlyTechnique(exercise),
    val note: String? = null,
  ) : EditChangeUi

  /** [block] holds the exercises the edit itself added, not those of the current plan (#627). */
  data class BlockAdded(val block: BlockSheetTarget) : EditChangeUi

  /** [block] holds the exercises the block had when the edit removed it (#627). */
  data class BlockRemoved(val block: BlockSheetTarget) : EditChangeUi

  /** One-based block number; the screen shows a plain label, not a path or index. */
  data class BlockChanged(val block: Int) : EditChangeUi

  data object PlanTextChanged : EditChangeUi
}

/** One saved edit; [changes] are structural parts of the plan diff (F6). */
data class EditUi(
  val at: LocalDateTime,
  val source: EditSource,
  val feedbackText: String?,
  val changes: List<EditChangeUi>,
)

/** Check-in captured before the workout (F3); area names come from core:ui (#73). */
data class CheckinUi(
  val minutes: Int,
  val energy: Int?,
  val sore: List<BodyArea>,
  val note: String?,
)

/** Stateless content of the workout card: plan, fact, edits and feedback (F13). */
sealed interface HistoryDetailUiState {
  data object Loading : HistoryDetailUiState

  data object NotFound : HistoryDetailUiState

  /** Loading failed; the host supplies a user-facing explanation. */
  data class Error(val message: String) : HistoryDetailUiState

  data class Content(
    /** Workout id; the history row and the card share a title key built from it. */
    val id: String,
    val title: String,
    val date: LocalDate,
    val status: WorkoutStatus,
    /** Actual workout duration, computed by the host; distinct from check-in availability. */
    val durationMin: Int?,
    /** Total lifted kg of logged strength sets; null when no weight was logged. */
    val tonnageKg: Double?,
    val rationale: String,
    val checkin: CheckinUi?,
    val blocks: List<DetailBlockUi>,
    val edits: List<EditUi>,
    val effort: Int?,
    val howItWent: String?,
    /** Follow-up questions and answers of the debrief in order, shown under "how it went" (F19). */
    val followUp: List<FollowUpTurn> = emptyList(),
    /** Resolved place label; null when the record has no place known to the catalog. */
    val place: PlaceLabel? = null,
    /** Run sessions use a localized headline instead of the language-neutral stored title. */
    val isRunSession: Boolean = false,
    /** Completed with its debrief still waiting for extraction (F19). */
    val debriefPending: Boolean = false,
    /** The manual extraction is running; the action stays disabled until it finishes. */
    val processing: Boolean = false,
    /** The last manual attempt failed; the debrief stays pending and can be retried. */
    val processError: Boolean = false,
    /** Confirmation is a screen state, so it survives configuration changes with the ViewModel. */
    val deleteConfirmation: Boolean = false,
    /** A failed delete is reported inside the same confirmation dialog. */
    val deleteError: Boolean = false,
  ) : HistoryDetailUiState
}
