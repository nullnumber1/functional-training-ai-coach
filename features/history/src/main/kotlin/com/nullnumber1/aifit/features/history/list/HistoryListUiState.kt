package com.nullnumber1.aifit.features.history.list

import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.features.history.PlaceLabel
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
  /** Resolved place label; null when the record has no place known to the catalog. */
  val place: PlaceLabel? = null,
  /** With the stored [title] it decides whether the headline is the localized free run. */
  val isRunSession: Boolean = false,
  /** Logged distance and time of a run session, shown as its own caption (F18). */
  val runLog: SetLog? = null,
  /** Completed without debrief extraction yet (F19, F13). */
  val debriefPending: Boolean = false,
  /** The saved debrief text, shown while the facts are still pending. */
  val debriefText: String? = null,
)

/** States of the history list. [Content] rows are ordered newest first. */
sealed interface HistoryListUiState {
  data object Loading : HistoryListUiState

  data object Empty : HistoryListUiState

  /** Reading the history failed; the screen shows a retry hint instead of endless loading. */
  data object Error : HistoryListUiState

  data class Content(val rows: List<HistoryRowUi>) : HistoryListUiState
}
