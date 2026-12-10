package com.nullnumber1.aifit.core.data.usecase

import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.db.DbTransaction
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.EditSource
import com.nullnumber1.aifit.core.model.history.FrozenBlockEditException
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.model.history.canEditBlock
import com.nullnumber1.aifit.core.model.replaceExercise
import kotlin.time.Clock
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Confirms a proposed exercise, adding it to the catalog and recording one manual plan edit (F5).
 */
fun interface NewExerciseConfirmer {
  suspend fun confirm(workoutId: String, blockIndex: Int, itemIndex: Int): ExerciseId
}

/**
 * Adds the proposal at [blockIndex]/[itemIndex] to the catalog and points every editable item
 * proposing the same movement (case-insensitively) in that plan at the new id. Blocks with recorded
 * facts are frozen (F6, D19): a proposal there is rejected before the catalog is written, and other
 * proposals there keep their snapshot. The record is read again immediately before the catalog
 * write, so a cancelled or changed workout cannot leave an unmatched exercise there. All
 * replacements are saved as one "before -> after" edit, so the history stays comparable. The
 * catalog write and the plan edit share one [DbTransaction], so a failed edit rolls the exercise
 * back; calls are serialized, so a repeated tap cannot add a second exercise.
 */
class ConfirmNewExercise(
  private val workouts: WorkoutRepository,
  private val catalog: CatalogRepository,
  private val clock: Clock,
  private val transaction: DbTransaction,
) : NewExerciseConfirmer {
  /** One confirmation per instance at a time: a repeated tap cannot write a second exercise. */
  private val writes = Mutex()

  override suspend fun confirm(
    workoutId: String,
    blockIndex: Int,
    itemIndex: Int,
  ): ExerciseId = writes.withLock {
    val seen = requireNotNull(workouts.get(workoutId)) { "Workout not found: $workoutId" }
    val seenProposal = proposal(seen, blockIndex, itemIndex)

    // The catalog must be written before the edit to obtain the id, so validate a fresh snapshot
    // first: a rejected edit would otherwise leave an orphan exercise and duplicate ids on retry.
    val record = requireNotNull(workouts.get(workoutId)) { "Workout not found: $workoutId" }
    val proposed = proposal(record, blockIndex, itemIndex)
    require(proposed.name.equals(seenProposal.name, ignoreCase = true)) {
      "blocks[$blockIndex].items[$itemIndex] changed while the exercise was being confirmed"
    }

    transaction.run {
      val id = catalog.addCustom(proposed)
      var after = record.plan
      record.plan.blocks.forEachIndexed { b, sourceBlock ->
        if (record.canEditBlock(b)) {
          sourceBlock.items.forEachIndexed { i, sourceItem ->
            val name = sourceItem.newExercise?.name
            if (name != null && name.equals(proposed.name, ignoreCase = true)) {
              after = after.replaceExercise(b, i, id.value)
            }
          }
        }
      }
      workouts.applyEdit(
        workoutId,
        Edit(
          at = clock.now(),
          source = EditSource.Manual,
          feedbackText = null,
          before = record.plan,
          after = after,
        ),
      )
      id
    }
  }

  /** Validates every condition the repository checks, before the catalog is written. */
  private fun proposal(record: WorkoutRecord, blockIndex: Int, itemIndex: Int): NewExercise {
    require(record.status == WorkoutStatus.Generated || record.status == WorkoutStatus.InProgress) {
      "Cannot confirm an exercise for a ${record.status} workout: ${record.id}"
    }
    val plan = record.plan
    require(blockIndex in plan.blocks.indices) {
      "blocks[$blockIndex] is out of bounds: plan has ${plan.blocks.size} blocks"
    }
    val block = plan.blocks[blockIndex]
    require(itemIndex in block.items.indices) {
      "blocks[$blockIndex].items[$itemIndex] is out of bounds: block has ${block.items.size} items"
    }
    val proposed =
      checkNotNull(block.items[itemIndex].newExercise) {
        "blocks[$blockIndex].items[$itemIndex] has no newExercise"
      }
    if (!record.canEditBlock(blockIndex)) throw FrozenBlockEditException(blockIndex)
    return proposed
  }
}
