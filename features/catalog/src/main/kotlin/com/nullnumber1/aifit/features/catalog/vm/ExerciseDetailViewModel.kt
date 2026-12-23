package com.nullnumber1.aifit.features.catalog.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.isRunSession
import com.nullnumber1.aifit.core.model.history.summary.ExerciseStats
import com.nullnumber1.aifit.core.model.history.summary.ExerciseStatsCalculator
import com.nullnumber1.aifit.core.model.resolveExerciseId
import com.nullnumber1.aifit.features.catalog.detail.ExerciseDetailUi
import com.nullnumber1.aifit.features.catalog.detail.ExerciseDetailUiState
import com.nullnumber1.aifit.features.catalog.detail.SessionFacts
import com.nullnumber1.aifit.features.catalog.detail.SetFact
import com.nullnumber1.aifit.features.catalog.detail.WeightPoint
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

private const val STOP_TIMEOUT_MS = 5_000L
private const val MAX_SESSIONS = 5

/**
 * Connected exercise card (F12/F13). The catalog entry and the completed history are observed
 * together; dates come from stored records, so no wall clock is needed here. A failed read becomes
 * [ExerciseDetailUiState.Error] and [retry] re-observes both flows.
 */
class ExerciseDetailViewModel(
  private val exerciseId: String,
  catalog: CatalogRepository,
  workouts: WorkoutRepository,
  private val zone: ZoneId,
) : ViewModel() {

  private val restart = MutableStateFlow(0)

  val state: StateFlow<ExerciseDetailUiState> =
    restart
      .flatMapLatest {
        combine(
            catalog.observeAll(),
            workouts.observeAll(),
            catalog.observeTexts(),
          ) { exercises, records, texts ->
            val exercise = exercises.firstOrNull { it.id.value == exerciseId }
            if (exercise == null) {
              ExerciseDetailUiState.NotFound
            } else {
              val text = texts[exerciseId]
              val local = text?.nameLocal.orEmpty()
              val stats =
                ExerciseStatsCalculator.exercises(records, zone).firstOrNull {
                  it.exerciseId == exerciseId
                }
              ExerciseDetailUiState.Content(
                exercise =
                  ExerciseDetailUi(
                    id = exercise.id.value,
                    name = local.ifEmpty { exercise.name },
                    pattern = exercise.pattern,
                    equipment = exercise.equipment,
                    muscles = exercise.primaryMuscles,
                    instructions =
                      if (local.isEmpty()) exercise.instructions
                      else text?.steps ?: exercise.instructions,
                    images = exercise.images,
                    custom = exercise.id.isCustom(),
                    level = exercise.level,
                    nameEnglish =
                      local
                        .takeIf { it.isNotEmpty() }
                        ?.let { text?.nameEnglish?.takeIf { it.isNotEmpty() } },
                    source = text?.source,
                  ),
                topKg =
                  stats?.sessions.orEmpty().mapNotNull { session ->
                    session.topKg?.let { WeightPoint(session.date, it.toFloat()) }
                  },
                lastSessions = lastSessions(records, stats),
                sessionCount = stats?.sessions.orEmpty().size,
              )
            }
          }
          .catch { failure ->
            if (failure is CancellationException) throw failure
            emit(ExerciseDetailUiState.Error)
          }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = ExerciseDetailUiState.Loading,
      )

  /** Re-reads the catalog and the history after a failed load; other states are left alone. */
  fun retry() {
    if (state.value !is ExerciseDetailUiState.Error) return
    restart.value++
  }

  /** Newest first, at most five; a session with no facts still gets its date and workout title. */
  private fun lastSessions(
    records: List<WorkoutRecord>,
    stats: ExerciseStats?,
  ): List<SessionFacts> {
    val byId = records.associateBy { it.id }
    return stats?.sessions.orEmpty().asReversed().take(MAX_SESSIONS).map { session ->
      val record = byId.getValue(session.workoutId)
      SessionFacts(
        date = session.date,
        sets = sets(record),
        workoutTitle = record.plan.title,
        isRunSession = record.isRunSession(),
      )
    }
  }

  /** Done facts of every position of this exercise in one workout, in setIndex order. */
  private fun sets(record: WorkoutRecord): List<SetFact> {
    val positions =
      record.plan.blocks
        .withIndex()
        .flatMap { (blockIndex, block) ->
          block.items.withIndex().mapNotNull { (itemIndex, item) ->
            if (item.exerciseId?.let(::resolveExerciseId) == exerciseId) blockIndex to itemIndex
            else null
          }
        }
        .toSet()
    return record.setLogs
      .filter { log -> log.done && (log.blockIndex to log.itemIndex) in positions }
      .sortedBy { it.setIndex }
      .mapNotNull { log ->
        val reps = log.reps?.takeIf { it > 0 }
        val timeSec = log.timeSec?.takeIf { it > 0 }
        val distanceM = log.distanceM?.takeIf { it > 0 }
        if (reps == null && timeSec == null && distanceM == null) {
          // A weight with no reps, time or distance is not a fact.
          null
        } else {
          SetFact(kg = log.kg, reps = reps, timeSec = timeSec, distanceM = distanceM)
        }
      }
  }
}
