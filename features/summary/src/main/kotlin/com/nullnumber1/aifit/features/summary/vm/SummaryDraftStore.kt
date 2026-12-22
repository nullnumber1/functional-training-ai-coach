package com.nullnumber1.aifit.features.summary.vm

import androidx.lifecycle.SavedStateHandle
import com.nullnumber1.aifit.core.data.workout.DebriefDraft
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.limitFreeText
import com.nullnumber1.aifit.features.summary.SummaryUiState
import com.nullnumber1.aifit.features.summary.SummaryUiState.Companion.MAX_EFFORT
import com.nullnumber1.aifit.features.summary.SummaryUiState.Companion.MIN_EFFORT
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The unsaved form of one summary: effort, block marks and the note (F19). The database keeps it
 * with the workout, so it survives leaving the screen (#689). The saved state of the navigation
 * entry holds a second copy of the same form; the newer of the two is shown.
 *
 * Writes run in [scope], which outlives the screen: the last change before Back is not lost.
 */
internal class SummaryDraftStore(
  private val workoutId: String,
  private val workouts: WorkoutRepository,
  private val savedStateHandle: SavedStateHandle,
  private val scope: CoroutineScope,
) {
  /** The newest form; written on the main thread, read by the writes in [scope]. */
  private val latest = MutableStateFlow(DebriefDraft())
  private val writes = Mutex()

  /**
   * The form to open the summary with, cut to what the screen can show: an oversized note is
   * limited, and marks outside the [blockCount] blocks of the plan are dropped.
   */
  suspend fun load(blockCount: Int): DebriefDraft {
    val stored = workouts.debriefDraft(workoutId)
    val saved = savedDraft()
    // A process can end between the two copies: before a database write is done, or before the
    // system asks for the saved state.
    val savedIsNewer = saved != null && (stored == null || saved.revision > stored.revision)
    val newest = (if (savedIsNewer) saved else stored) ?: DebriefDraft()
    val draft =
      newest.copy(
        effort = newest.effort?.takeIf { it in MIN_EFFORT..MAX_EFFORT },
        howItWent = newest.howItWent.limitFreeText(),
        blockRatings = newest.blockRatings.filterKeys { it in 0 until blockCount },
      )
    latest.value = draft
    // An inherited oversized draft is clamped in memory; write it back so the next process
    // death cannot put the original text into the bundle again.
    if (saved != null) keepInSavedState(draft)
    if (savedIsNewer) store(draft)
    return draft
  }

  /** Keeps the form of [summary]; an unchanged form is not written again. */
  fun save(summary: SummaryUiState) {
    val previous = latest.value
    val draft = DebriefDraft(summary.effort, summary.howItWent, ratings(summary), previous.revision)
    if (draft == previous) return
    val changed = draft.copy(revision = previous.revision + 1)
    latest.value = changed
    keepInSavedState(changed)
    store(changed)
  }

  /** One write at a time, and only of the newest form: typing does not queue up old texts. */
  private fun store(draft: DebriefDraft) {
    scope.launch { writes.withLock { if (latest.value == draft) write(draft) } }
  }

  private suspend fun write(draft: DebriefDraft) {
    try {
      workouts.saveDebriefDraft(workoutId, draft)
    } catch (cancellation: CancellationException) {
      throw cancellation
    } catch (_: Exception) {
      // The form stays on the screen and in the saved state; the next change writes all of it.
    }
  }

  private fun keepInSavedState(draft: DebriefDraft) {
    savedStateHandle[KEY_EFFORT] = draft.effort
    savedStateHandle[KEY_HOW_IT_WENT] = draft.howItWent
    savedStateHandle[KEY_BLOCK_RATINGS] = encodeRatings(draft.blockRatings)
    savedStateHandle[KEY_DRAFT_REVISION] = draft.revision
  }

  private fun savedDraft(): DebriefDraft? {
    val note = savedStateHandle.get<String>(KEY_HOW_IT_WENT) ?: return null
    return DebriefDraft(
      effort = savedStateHandle.get<Int>(KEY_EFFORT),
      howItWent = note,
      blockRatings = decodeRatings(savedStateHandle.get<List<String>>(KEY_BLOCK_RATINGS).orEmpty()),
      // Absent in a state saved by a version without the database copy.
      revision = savedStateHandle.get<Long>(KEY_DRAFT_REVISION) ?: 0L,
    )
  }
}
