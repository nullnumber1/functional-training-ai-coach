package com.nullnumber1.aifit.features.history.list

import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.DEFAULT_PLACE_ID
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import java.time.LocalDate

/** One workout in the history list: plan summary plus the outcome when it is known. */
data class HistoryRowUi(
  val id: String,
  val date: LocalDate,
  val title: String,
  val durationMinutes: Int?,
  val blockKinds: List<BlockKind>,
  val effort: Int?,
  val status: WorkoutStatus,
  /** Display name of the workout's place; legacy records use the default place (F17). */
  val place: String = DEFAULT_PLACE_ID,
)

/** States of the history list. [Content] rows are ordered newest first. */
sealed interface HistoryListUiState {
  data object Loading : HistoryListUiState

  data object Empty : HistoryListUiState

  /** Reading the history failed; the screen shows a retry hint instead of endless loading. */
  data object Error : HistoryListUiState

  data class Content(val rows: List<HistoryRowUi>) : HistoryListUiState
}
