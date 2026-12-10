package com.nullnumber1.aifit.features.catalog.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nullnumber1.aifit.core.catalog.available
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.inventory.EquipmentRepository
import com.nullnumber1.aifit.core.data.usecase.NewExerciseConfirmer
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.features.catalog.list.CatalogFilter
import com.nullnumber1.aifit.features.catalog.list.CatalogUiState
import com.nullnumber1.aifit.features.catalog.list.ExerciseRowUi
import com.nullnumber1.aifit.features.catalog.list.SuggestionUi
import com.nullnumber1.aifit.features.catalog.list.applyFilter
import com.nullnumber1.aifit.features.catalog.list.key
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val STOP_TIMEOUT_MS = 5_000L

/** One-shot signals of the connected catalog screen (F5/F12). */
sealed interface CatalogEvent {
  data class Open(val exerciseId: String) : CatalogEvent

  data object ConfirmFailed : CatalogEvent
}

/**
 * Connected catalog: the library, the gym inventory and the next workout are observed together.
 * Availability comes from the inventory; the filter only narrows the rows, never the chip counts.
 */
class CatalogViewModel(
  catalog: CatalogRepository,
  equipment: EquipmentRepository,
  workouts: WorkoutRepository,
  private val confirmer: NewExerciseConfirmer,
) : ViewModel() {

  private val filter = MutableStateFlow(CatalogFilter())
  private val confirming = MutableStateFlow<Set<String>>(emptySet())
  private val effects = Channel<CatalogEvent>(Channel.BUFFERED)

  private val restart = MutableStateFlow(0)

  val state: StateFlow<CatalogUiState> =
    restart
      .flatMapLatest {
        // Built per subscription: retry must re-evaluate the repository's flows, not reuse a failed
        // one captured at construction. Combine accepts five flows, so entries and text travel as
        // one pair.
        val catalogData =
          catalog.observeAll().combine(catalog.observeTexts()) { exercises, texts ->
            exercises to texts
          }
        combine(
            catalogData,
            equipment.observe(),
            workouts.observeNext(),
            filter,
            confirming,
          ) { data, statuses, next, filter, confirming ->
            val (exercises, texts) = data
            val rows = exercises.map { exercise ->
              val text = texts[exercise.id.value]
              val local = text?.nameLocal.orEmpty()
              ExerciseRowUi(
                id = exercise.id.value,
                name = local.ifEmpty { exercise.name },
                nameEnglish =
                  local
                    .takeIf { it.isNotEmpty() }
                    ?.let { text?.nameEnglish?.takeIf { it.isNotEmpty() } },
                pattern = exercise.pattern,
                equipment = exercise.equipment,
                custom = exercise.id.isCustom(),
                available = exercise.available(statuses),
              )
            }
            // Widen the flow's type so the catch below may emit Error next to Content.
            val content: CatalogUiState =
              CatalogUiState.Content(
                filter = filter,
                rows = applyFilter(rows, filter),
                suggestions = suggestions(next),
                confirming = confirming,
                patternCounts =
                  MovementPattern.entries.associateWith { pattern ->
                    rows.count { it.pattern == pattern }
                  },
                equipmentCounts =
                  Equipment.entries.associateWith { item -> rows.count { item in it.equipment } },
              )
            content
          }
          .catch { failure ->
            if (failure is CancellationException) throw failure
            emit(CatalogUiState.Error)
          }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = CatalogUiState.Loading,
      )

  /** Re-observes the repositories after a failed load; other states are left alone. */
  fun retry() {
    if (state.value !is CatalogUiState.Error) return
    restart.value++
  }

  /** Navigation and snackbar signals; [CatalogRoute] is the only consumer. */
  val events: Flow<CatalogEvent> = effects.receiveAsFlow()

  fun onQuery(query: String) {
    filter.value = filter.value.copy(query = query)
  }

  fun onTogglePattern(pattern: MovementPattern) {
    val patterns = filter.value.patterns
    filter.value =
      filter.value.copy(
        patterns = if (pattern in patterns) patterns - pattern else patterns + pattern,
      )
  }

  fun onToggleEquipment(equipment: Equipment) {
    val selected = filter.value.equipment
    filter.value =
      filter.value.copy(
        equipment = if (equipment in selected) selected - equipment else selected + equipment,
      )
  }

  fun clearFilters() {
    filter.value = CatalogFilter()
  }

  fun openExercise(exerciseId: String) {
    effects.trySend(CatalogEvent.Open(exerciseId))
  }

  /**
   * Adds the proposal at its plan position. The key stays in [CatalogUiState.Content.confirming]
   * for the whole call; a failure is reported once as a snackbar signal.
   */
  fun confirm(suggestion: SuggestionUi) {
    val key = suggestion.key()
    if (key in confirming.value) return
    confirming.value = confirming.value + key
    viewModelScope.launch {
      try {
        confirmer.confirm(suggestion.workoutId, suggestion.blockIndex, suggestion.itemIndex)
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (_: Exception) {
        effects.send(CatalogEvent.ConfirmFailed)
      } finally {
        confirming.value = confirming.value - key
      }
    }
  }

  /** Proposals belong to the next workout and only while it is still editable (F5/F9). */
  private fun suggestions(next: WorkoutRecord?): List<SuggestionUi> =
    next
      ?.let { record ->
        record
          .takeIf { it.status == WorkoutStatus.Generated || it.status == WorkoutStatus.InProgress }
          ?.plan
          ?.blocks
          ?.flatMapIndexed { blockIndex, block ->
            block.items.mapIndexedNotNull { itemIndex, item ->
              item.newExercise?.let { proposed ->
                SuggestionUi(
                  workoutId = record.id,
                  blockIndex = blockIndex,
                  itemIndex = itemIndex,
                  name = proposed.name,
                  pattern = proposed.pattern,
                  equipment = proposed.equipment,
                  description = proposed.description,
                )
              }
            }
          }
      }
      .orEmpty()
}
