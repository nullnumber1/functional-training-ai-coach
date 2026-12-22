package com.nullnumber1.aifit.features.history.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.catalog.localizedNames
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.history.summary.HistorySummaryCalculator
import com.nullnumber1.aifit.core.model.withMergedIds
import com.nullnumber1.aifit.core.ui.label.AppDateFormatter
import com.nullnumber1.aifit.core.ui.technique.TechniqueContent
import com.nullnumber1.aifit.core.ui.technique.techniqueContentFor
import java.time.ZoneId
import kotlin.time.Clock
import kotlin.time.toJavaInstant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

private const val STOP_TIMEOUT_MS = 5_000L

/** Names and types travel together so the screen can apply one display rule to each place. */
private fun WorkoutRepository.observePlaceLabels() =
  combine(observePlaceNames(), observePlaceTypes()) { names, types -> names to types }

/**
 * Connected progress screen (F13). Workouts and the catalog are observed together: the summary uses
 * movement patterns for recency and localized names for every chart caption. The selected lift
 * starts at the first key exercise and survives data updates while it remains in the selection.
 */
class ProgressViewModel(
  workouts: WorkoutRepository,
  private val catalog: CatalogRepository,
  private val clock: Clock = Clock.System,
  zone: ZoneId,
) : ViewModel() {

  private val selectedExercise = MutableStateFlow<String?>(null)
  private val retryRead = MutableStateFlow(0)
  // No user-visible date is built until the screen supplies the formatter for its locale.
  private val dateFormatter = MutableStateFlow<AppDateFormatter?>(null)

  val state: StateFlow<ProgressVmState> =
    retryRead
      .flatMapLatest {
        combine(
            workouts.observeAll(),
            catalog.observeAll().combine(catalog.observeTexts()) { exercises, texts ->
              exercises to texts
            },
            workouts.observePlaceLabels(),
            selectedExercise,
            dateFormatter,
          ) { records, (exercises, texts), placeLabels, selected, formatter ->
            val (placeNames, placeTypes) = placeLabels
            if (formatter == null) {
              ProgressVmState.Loading
            } else {
              val patternsById = exercises.associate { it.id.value to it.pattern }.withMergedIds()
              val (names) = localizedNames(exercises, texts)
              val summary =
                HistorySummaryCalculator.calculate(
                  records,
                  patternsById,
                  zone,
                  clock.now().toJavaInstant().atZone(zone).toLocalDate(),
                  placeNames = placeNames,
                )
              progressState(summary, names, selected, formatter, placeTypes)
            }
          }
          .catch { failure ->
            if (failure is CancellationException) throw failure
            emit(ProgressVmState.Error)
          }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = ProgressVmState.Loading,
      )

  /** Resubscribes to the repository flows after a failed read. */
  fun retryLoad() {
    retryRead.update { it + 1 }
  }

  fun selectExercise(id: String) {
    selectedExercise.value = id
  }

  /** Technique of one lift, resolved by id and the name the chart already shows. */
  suspend fun techniqueContent(exerciseId: String, name: String): TechniqueContent? =
    catalog.techniqueContentFor(exerciseId, name)

  /** Supplied by the screen, whose configuration locale follows the app's language selection. */
  fun setDateFormatter(formatter: AppDateFormatter) {
    dateFormatter.value = formatter
  }
}
