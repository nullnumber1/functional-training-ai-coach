package com.nullnumber1.aifit.features.workout.run.vm

import com.nullnumber1.aifit.core.ai.usecase.ReworkOutcome
import com.nullnumber1.aifit.core.ai.usecase.WorkoutReworker
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.history.Edit
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update

internal val FIXED_NOW = Instant.parse("2026-12-08T09:00:00Z")

/** App scope for tests that never start a model download. */
internal val noOpAppScope = CoroutineScope(EmptyCoroutineContext)

internal class FixedClock : Clock {
  override fun now(): Instant = FIXED_NOW
}

/** Adds edit recording to the shared run fake without changing its other behaviour. */
internal class EditableRunWorkouts(private val base: FakeRunWorkouts) : WorkoutRepository by base {
  val edits = mutableListOf<Edit>()
  var failApply = false

  /** Runs before the change is visible. */
  var beforeApply: suspend () -> Unit = {}

  /** Runs after the change is visible and before the caller gets the answer. */
  var afterApply: suspend () -> Unit = {}

  override suspend fun applyEdit(id: String, edit: Edit) {
    if (failApply) error("synthetic stale plan")
    beforeApply()
    edits += edit
    base.flow.update { current -> current?.copy(plan = edit.after, edits = current.edits + edit) }
    afterApply()
  }
}

internal class RecordingReworker(
  private val outcome: ReworkOutcome = ReworkOutcome.Reworked,
) : WorkoutReworker {
  val calls = mutableListOf<Pair<String, String>>()

  override suspend fun rework(workoutId: String, feedback: String): ReworkOutcome {
    calls += workoutId to feedback
    return outcome
  }
}

internal fun newItem(exerciseId: String) =
  Item(exerciseId, null, 3, 10, null, null, null, null, null, null)
