package com.nullnumber1.aifit.features.workout.model

import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.addItem
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.EditSource
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.canEditBlock
import com.nullnumber1.aifit.core.model.history.canRestructure
import com.nullnumber1.aifit.core.model.removeItem
import com.nullnumber1.aifit.core.model.withItem
import com.nullnumber1.aifit.core.model.withTimer
import kotlin.time.Clock

/**
 * Shared manual-edit rules (F6, D19) of the preview and the run. Every accepted change is one
 * atomic Manual edit: the record keeps both plan snapshots and adopts [Edit.after]. A frozen block
 * or an out-of-range index is ignored without a write.
 */
internal class PlanEditor(
  private val workouts: WorkoutRepository,
  private val clock: Clock = Clock.System,
) {
  fun canEdit(record: WorkoutRecord, block: Int): Boolean =
    block in record.plan.blocks.indices && record.canEditBlock(block)

  fun canRestructure(record: WorkoutRecord, block: Int): Boolean =
    canEdit(record, block) && record.canRestructure(block)

  /** Saves one item of an unlocked block; a late sheet callback cannot write a frozen block. */
  suspend fun saveItem(
    workoutId: String,
    record: WorkoutRecord,
    block: Int,
    item: Int,
    value: Item,
  ): Boolean {
    if (!canEdit(record, block) || item !in record.plan.blocks[block].items.indices) return false
    apply(workoutId, record.plan, record.plan.withItem(block, item, value))
    return true
  }

  /** Removing an item shifts later indices, so only restructurable blocks accept it. */
  suspend fun deleteItem(
    workoutId: String,
    record: WorkoutRecord,
    block: Int,
    item: Int,
  ): Boolean {
    val canDelete =
      canRestructure(record, block) &&
        item in record.plan.blocks[block].items.indices &&
        !(record.plan.blocks.size == 1 && record.plan.blocks[0].items.size == 1)
    if (!canDelete) return false
    apply(workoutId, record.plan, record.plan.removeItem(block, item))
    return true
  }

  /** A new position carries the standard dose; the rest of the fields stay unset (F5). */
  suspend fun addItem(
    workoutId: String,
    record: WorkoutRecord,
    block: Int,
    exerciseId: String,
  ): Boolean {
    if (!canRestructure(record, block)) return false
    val item = Item(exerciseId, null, 3, 10, null, null, null, null, null, null)
    apply(workoutId, record.plan, record.plan.addItem(block, item))
    return true
  }

  suspend fun saveTimer(
    workoutId: String,
    record: WorkoutRecord,
    block: Int,
    timer: TimerSpec,
  ): Boolean {
    if (!canEdit(record, block)) return false
    apply(workoutId, record.plan, record.plan.withTimer(block, timer))
    return true
  }

  private suspend fun apply(workoutId: String, before: WorkoutPlan, after: WorkoutPlan) {
    workouts.applyEdit(
      workoutId,
      Edit(at = clock.now(), source = EditSource.Manual, feedbackText = null, before, after),
    )
  }
}
