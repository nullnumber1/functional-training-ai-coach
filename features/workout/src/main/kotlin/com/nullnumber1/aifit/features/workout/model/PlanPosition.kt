package com.nullnumber1.aifit.features.workout.model

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.WorkoutPlan

/** A block, or one exercise of it when [item] is set. Valid only for the plan it was read from. */
internal data class PlanPosition(val block: Int, val item: Int?)

/**
 * Where the block or exercise at [position] of the [before] plan stands in this one. An exercise is
 * followed when another one or a whole block before it was removed. Null when it is gone, was
 * changed, or cannot be told from an equal neighbour: a wrong guess would change another exercise.
 */
internal fun WorkoutPlan.locate(before: WorkoutPlan, position: PlanPosition): PlanPosition? {
  val source = before.blocks.getOrNull(position.block)
  val block =
    before.blocks.indexIn(blocks, position.block)?.takeIf {
      source != null && blocks[it].isSameBlockAs(source)
    }
  if (source == null || block == null || position.item == null) {
    return block?.let { PlanPosition(it, item = null) }
  }
  val items = blocks[block].items
  return source.items
    .indexIn(items, position.item)
    ?.takeIf { items[it] == source.items[position.item] }
    ?.let { PlanPosition(block, it) }
}

/** Dose, timer and list edits keep the block; a block with none of its exercises is another one. */
private fun Block.isSameBlockAs(other: Block): Boolean =
  kind == other.kind &&
    format == other.format &&
    note == other.note &&
    exercises().any { it in other.exercises() }

private fun Block.exercises(): List<String?> = items.map { it.exerciseId ?: it.newExercise?.name }

/**
 * Index in [after] of the element at [index]. A list that did not shrink keeps its positions, so
 * the caller compares the content. One removal shifts the elements after it; any other change of a
 * shorter list gives null.
 */
private fun <T> List<T>.indexIn(after: List<T>, index: Int): Int? {
  if (index !in indices || after.size >= size) return index.takeIf { it in indices }
  val removed = indices.first { after.getOrNull(it) != this[it] }
  // Within a run of equal elements the lists do not tell which one was removed.
  val ambiguous = index <= removed && subList(index, removed + 1).all { it == this[removed] }
  return when {
    ambiguous || filterIndexed { current, _ -> current != removed } != after -> null
    index < removed -> index
    else -> index - 1
  }
}
