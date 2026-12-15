package com.nullnumber1.aifit.features.history.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.features.history.list.HistoryListUiState
import java.time.ZoneId
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

private const val STOP_TIMEOUT_MS = 5_000L

/**
 * Connected history list (F13). Generated sessions are future workouts and never appear here; every
 * other record becomes a row, an empty history is reported as [HistoryListUiState.Empty], and a
 * failed read is reported as [HistoryListUiState.Error].
 *
 * [clock] is reserved for future relative dates ("N days ago") in the connected-screen contract. No
 * current state depends on it: dates come from the stored record, converted into [zone].
 */
class HistoryListViewModel(
  workouts: WorkoutRepository,
  zone: ZoneId,
  clock: Clock = Clock.System,
) : ViewModel() {

  val state: StateFlow<HistoryListUiState> =
    combine(
        workouts.observeAll(),
        workouts.observePlaceNames(),
        workouts.observePlaceTypes(),
      ) { records, placeNames, placeTypes ->
        val rows = historyRows(records, zone, placeNames, placeTypes)
        if (rows.isEmpty()) HistoryListUiState.Empty else HistoryListUiState.Content(rows)
      }
      .catch { failure ->
        if (failure is CancellationException) throw failure
        emit(HistoryListUiState.Error)
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = HistoryListUiState.Loading,
      )
}
