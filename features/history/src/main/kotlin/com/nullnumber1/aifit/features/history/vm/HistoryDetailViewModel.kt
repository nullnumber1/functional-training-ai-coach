package com.nullnumber1.aifit.features.history.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.catalog.localizedNames
import com.nullnumber1.aifit.core.data.workout.PendingDebriefProcessor
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.model.withMergedIds
import com.nullnumber1.aifit.core.ui.technique.TechniqueContent
import com.nullnumber1.aifit.core.ui.technique.techniqueContent
import java.time.ZoneId
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val STOP_TIMEOUT_MS = 5_000L

/**
 * Connected workout card (F13). The record and the catalog name map are observed together so an
 * exercise added later keeps its name. A missing record is [HistoryDetailVmState.NotFound]; the
 * Route resolves the unit-bearing captions before handing the state to the stateless screen.
 *
 * Deletion is a two-step action: the confirmation lives in the state so it survives rotation, and
 * only [confirmDelete] writes. A failed write keeps the confirmation open and reports the failure,
 * so the user can retry; cancellation is never turned into a UI error. [backEvents] then asks the
 * Route for the same back navigation the top bar uses.
 *
 * [clock] is reserved for future relative dates in the connected-screen contract; all shown times
 * are stored instants converted into [zone], so nothing here reads the wall clock yet.
 */
class HistoryDetailViewModel(
  private val workoutId: String,
  private val workouts: WorkoutRepository,
  catalog: CatalogRepository,
  zone: ZoneId,
  clock: Clock = Clock.System,
) : ViewModel() {

  private val deleteConfirmation = MutableStateFlow(false)
  private val deleteError = MutableStateFlow(false)
  private val processing = MutableStateFlow(false)
  private val processError = MutableStateFlow(false)
  private var deleting = false

  private val actions =
    combine(deleteConfirmation, deleteError, processing, processError) { c, d, p, pe ->
      Actions(c, d, p, pe)
    }

  val state: StateFlow<HistoryDetailVmState> =
    combine(
        workouts.observe(workoutId),
        // One catalog snapshot resolves the localized title, the English caption and the technique
        // of every exercise, so a tapped history row opens the same sheet as the preview does.
        catalog.observeAll().combine(catalog.observeTexts()) { exercises, texts ->
          val (names, englishNames) = localizedNames(exercises, texts)
          CatalogSnapshot(
            names = names,
            englishNames = englishNames,
            // Merged ids point at the kept exercise, so an item stored under a dropped id opens
            // the same sheet as the current one (#417, #443).
            techniques =
              exercises
                .associate { it.id.value to techniqueContent(it, it.name, texts[it.id.value]) }
                .withMergedIds(),
          )
        },
        workouts.observePlaceNames(),
        workouts.observePlaceTypes(),
        actions,
      ) { record, snapshot, placeNames, placeTypes, action ->
        if (record == null) {
          HistoryDetailVmState.NotFound
        } else {
          detailState(
              record,
              snapshot.names,
              zone,
              placeNames,
              placeTypes,
              snapshot.englishNames,
              snapshot.techniques,
            )
            .copy(
              deleteConfirmation = action.confirming,
              deleteError = action.deleteFailed,
              processing = action.processing,
              processError = action.processFailed,
            )
        }
      }
      .catch { failure ->
        if (failure is CancellationException) throw failure
        emit(HistoryDetailVmState.Error)
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = HistoryDetailVmState.Loading,
      )

  private val navigation = Channel<Unit>(Channel.BUFFERED)
  val backEvents = navigation.receiveAsFlow()

  private data class CatalogSnapshot(
    val names: Map<String, String>,
    val englishNames: Map<String, String>,
    val techniques: Map<String, TechniqueContent>,
  )

  private data class Actions(
    val confirming: Boolean,
    val deleteFailed: Boolean,
    val processing: Boolean,
    val processFailed: Boolean,
  )

  /**
   * Extracts the facts of a pending debrief on demand (F19); failures leave it pending. [debriefs]
   * comes from the host so the ViewModel does not depend on the AI layer.
   */
  fun processNow(debriefs: PendingDebriefProcessor) {
    val content = state.value as? HistoryDetailVmState.Content ?: return
    if (!content.debriefPending || content.processing) return
    processing.value = true
    processError.value = false
    viewModelScope.launch {
      val done =
        try {
          debriefs.processOne(workoutId)
        } catch (cancellation: CancellationException) {
          throw cancellation
        } catch (_: Exception) {
          false
        }
      processing.value = false
      if (!done) processError.value = true
    }
  }

  /** Opens confirmation only for workouts that history can remove (#403). */
  fun requestDelete() {
    val content = state.value as? HistoryDetailVmState.Content ?: return
    if (content.status != WorkoutStatus.Completed && content.status != WorkoutStatus.Cancelled) {
      return
    }
    deleteError.value = false
    deleteConfirmation.value = true
  }

  /** Cancel and tapping outside the dialog both leave the record untouched. */
  fun dismissDelete() {
    deleteConfirmation.value = false
    deleteError.value = false
  }

  /** Deletes once, then asks the Route to return to the history list. */
  fun confirmDelete() {
    if (deleting || !deleteConfirmation.value) return
    deleting = true
    deleteError.value = false
    viewModelScope.launch {
      val deleted =
        try {
          workouts.delete(workoutId)
          true
        } catch (cancellation: CancellationException) {
          throw cancellation
        } catch (_: Exception) {
          false
        }
      if (!deleted) {
        deleting = false
        deleteError.value = true
        return@launch
      }
      deleting = false
      deleteConfirmation.value = false
      navigation.send(Unit)
    }
  }
}
