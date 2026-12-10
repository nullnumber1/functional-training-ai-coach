package com.nullnumber1.aifit.core.model

/*
 * Pure edits of a WorkoutPlan (requirements F5, F6, F8). Every operation returns a new plan and
 * leaves the receiver untouched, so the caller can store Edit(before, after) atomically (D19).
 * An invalid index throws IllegalArgumentException with the path, e.g. blocks[3] or
 * blocks[1].items[5].
 */

private fun WorkoutPlan.checkedBlock(index: Int): Block {
  require(index in blocks.indices) {
    "blocks[$index] is out of bounds: plan has ${blocks.size} blocks"
  }
  return blocks[index]
}

private fun Block.checkedItem(index: Int, blockIndex: Int): Item {
  require(index in items.indices) {
    "blocks[$blockIndex].items[$index] is out of bounds: block has ${items.size} items"
  }
  return items[index]
}

private fun <T> List<T>.replacedAt(index: Int, value: T): List<T> = mapIndexed { current, element ->
  if (current == index) value else element
}

/** Confirms a proposed exercise: sets [exerciseId], clears the proposal, keeps the dose. */
fun WorkoutPlan.replaceExercise(block: Int, item: Int, exerciseId: String): WorkoutPlan {
  val target = checkedBlock(block)
  val current = target.checkedItem(item, block)
  return withItem(block, item, current.copy(exerciseId = exerciseId, newExercise = null))
}

/** Replaces one item of a block. */
fun WorkoutPlan.withItem(block: Int, item: Int, value: Item): WorkoutPlan {
  val target = checkedBlock(block)
  target.checkedItem(item, block)
  val updated = target.copy(items = target.items.replacedAt(item, value))
  return copy(blocks = blocks.replacedAt(block, updated))
}

/** Appends an item to the end of a block. */
fun WorkoutPlan.addItem(block: Int, value: Item): WorkoutPlan {
  val target = checkedBlock(block)
  val updated = target.copy(items = target.items + value)
  return copy(blocks = blocks.replacedAt(block, updated))
}

/**
 * Removes an item; an emptied block is removed with it.
 *
 * @throws IllegalArgumentException if the index is invalid or the removal would leave the plan with
 *   no blocks.
 */
fun WorkoutPlan.removeItem(block: Int, item: Int): WorkoutPlan {
  val target = checkedBlock(block)
  target.checkedItem(item, block)
  val remaining = target.items.filterIndexed { index, _ -> index != item }
  if (remaining.isEmpty()) {
    require(blocks.size > 1) { "blocks[$block] would be empty: cannot remove the last block" }
    return copy(blocks = blocks.filterIndexed { index, _ -> index != block })
  }
  return copy(blocks = blocks.replacedAt(block, target.copy(items = remaining)))
}

/** Replaces the timer of a block. */
fun WorkoutPlan.withTimer(block: Int, timer: TimerSpec): WorkoutPlan {
  val target = checkedBlock(block)
  return copy(blocks = blocks.replacedAt(block, target.copy(timer = timer)))
}

/** Removes a block; the last remaining block cannot be removed. */
fun WorkoutPlan.removeBlock(block: Int): WorkoutPlan {
  checkedBlock(block)
  require(blocks.size > 1) { "blocks[$block] is the last block: cannot remove it" }
  return copy(blocks = blocks.filterIndexed { index, _ -> index != block })
}

/**
 * Replaces the blocks listed in [frozen] with the same-index blocks of [original]. Returns null if
 * an index is outside either plan, including negative indices.
 *
 * Blocks are matched strictly by index: the structure must not shift before `max(frozen)`, so the
 * fact indices of a stored plan keep pointing at the same blocks (D19). This function cannot detect
 * such a shift on its own — check the reworked plan with `WorkoutRecord.acceptsRework` before
 * applying it.
 */
fun WorkoutPlan.withFrozenBlocks(original: WorkoutPlan, frozen: Set<Int>): WorkoutPlan? {
  if (frozen.any { it !in blocks.indices || it !in original.blocks.indices }) return null
  return copy(
    blocks =
      blocks.mapIndexed { index, block -> if (index in frozen) original.blocks[index] else block },
  )
}
