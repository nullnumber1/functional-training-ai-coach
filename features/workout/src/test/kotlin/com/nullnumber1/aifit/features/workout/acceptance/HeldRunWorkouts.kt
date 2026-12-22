package com.nullnumber1.aifit.features.workout.acceptance

import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.FactSource
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.requirePlanReplacement
import com.nullnumber1.aifit.features.workout.run.vm.FakeRunWorkouts
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.update

/**
 * The rules of the real store for an edit and a timer result: a stale plan and a change of a locked
 * block are rejected, and a timer result locks its block. A write can be held after its change is
 * visible and before the caller gets the answer, as it happens with a database transaction. An edit
 * can also be held before its change is visible, so a reader still sees the old plan.
 */
internal class HeldRunWorkouts(private val base: FakeRunWorkouts) : WorkoutRepository by base {
  val edits = mutableListOf<Edit>()
  var failWrites = false
  private var hold: CompletableDeferred<Unit>? = null
  private var commitHold: CompletableDeferred<Unit>? = null

  val record: WorkoutRecord?
    get() = base.flow.value

  fun holdWrites() {
    hold = CompletableDeferred()
  }

  fun releaseWrites() {
    checkNotNull(hold) { "setup: no write is held" }.complete(Unit)
  }

  fun holdCommits() {
    commitHold = CompletableDeferred()
  }

  fun releaseCommits() {
    checkNotNull(commitHold) { "setup: no commit is held" }.complete(Unit)
  }

  fun deleteWorkout() {
    base.flow.value = null
  }

  override suspend fun applyEdit(id: String, edit: Edit) {
    check(!failWrites) { "synthetic write failure" }
    val current = checkNotNull(get(id)) { "no workout $id" }
    check(current.plan == edit.before) { "the edit is based on a stale plan" }
    current.requirePlanReplacement(edit.after)
    commitHold?.await()
    edits += edit
    base.flow.update { it?.copy(plan = edit.after, edits = it.edits + edit) }
    hold?.await()
  }

  override suspend fun saveTimerDraft(id: String, result: MetconResult) {
    base.saveTimerDraft(id, result)
    val stored = result.copy(source = FactSource.Timer)
    base.flow.update { it?.copy(metconResults = it.metconResults + stored) }
    hold?.await()
  }
}
