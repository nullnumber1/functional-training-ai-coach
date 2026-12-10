package com.nullnumber1.aifit.features.catalog.list

import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.MovementPattern

/** One row of the exercise list. Availability comes from the inventory, not from the filter. */
data class ExerciseRowUi(
  val id: String,
  val name: String,
  val pattern: MovementPattern,
  val equipment: List<Equipment>,
  val custom: Boolean,
  val available: Boolean,
  /** English name shown as a separate second line when [name] is localized. */
  val nameEnglish: String? = null,
)

/** A coach proposal (`newExercise`) addressed by its place in the plan. */
data class SuggestionUi(
  val workoutId: String,
  val blockIndex: Int,
  val itemIndex: Int,
  val name: String,
  val pattern: MovementPattern,
  val equipment: List<Equipment>,
  val description: String,
)

/** Key used by [CatalogUiState.Content.confirming] and by the island rows. */
internal fun SuggestionUi.key(): String = "$workoutId:$blockIndex:$itemIndex"

sealed interface CatalogUiState {
  data object Loading : CatalogUiState

  data class Content(
    val filter: CatalogFilter,
    /** Already filtered by the host; the screen never applies the filter again. */
    val rows: List<ExerciseRowUi>,
    val suggestions: List<SuggestionUi>,
    /** Suggestion keys whose confirmation is in flight. */
    val confirming: Set<String>,
    /**
     * Counts over the whole catalog before filtering, supplied by the host. Neither the query nor
     * chip selection changes them: [rows] is already filtered and cannot be used for stable counts.
     * A missing key means the count is unknown: that chip shows no number.
     */
    val patternCounts: Map<MovementPattern, Int>,
    val equipmentCounts: Map<Equipment, Int>,
  ) : CatalogUiState

  /**
   * Reading the catalog failed. The screen shows its own fixed message: a repository exception is
   * technical text and must never become UI copy.
   */
  data object Error : CatalogUiState
}
