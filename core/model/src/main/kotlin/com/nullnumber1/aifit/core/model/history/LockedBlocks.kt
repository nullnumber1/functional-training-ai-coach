package com.nullnumber1.aifit.core.model.history

import com.nullnumber1.aifit.core.model.WorkoutPlan

/** Blocks with recorded facts (F8): frozen for manual edits and AI rework (F6, D19). */
fun WorkoutRecord.lockedBlocks(): Set<Int> = buildSet {
  addAll(completedBlocks)
  addAll(setLogs.map { it.blockIndex })
  addAll(metconResults.map { it.blockIndex })
}

/** True when restructuring at [block] cannot shift the index of a recorded fact. */
fun WorkoutRecord.canRestructure(block: Int): Boolean = lockedBlocks().all { it < block }

/** True when [block] has no recorded fact and can be edited manually (F6, D19). */
fun WorkoutRecord.canEditBlock(block: Int): Boolean = block !in lockedBlocks()

/** An edit that breaks a block with a recorded fact (F6, D19). */
class FrozenBlockEditException(val blockIndex: Int) :
  IllegalStateException("Block $blockIndex has a recorded fact and is frozen")

/**
 * Rejects a plan replacement that changes any block with a recorded fact (F6, D19).
 *
 * Every locked block is frozen as a whole, whatever the source of its fact: completed, set log or
 * metcon result. Facts refer to [WorkoutRecord.plan] by index, so the block at each locked index
 * must be present and identical in the replacement, including its items, timer and note. Unlocked
 * blocks may change freely, including after the last locked one.
 *
 * @throws FrozenBlockEditException with the index of the first changed locked block.
 */
fun WorkoutRecord.requirePlanReplacement(after: WorkoutPlan) {
  firstChangedLockedBlock(after)?.let { throw FrozenBlockEditException(it) }
}

/** Index of a locked block missing or changed in [after], or null when every one is kept. */
private fun WorkoutRecord.firstChangedLockedBlock(after: WorkoutPlan): Int? =
  lockedBlocks().firstOrNull { index ->
    val before = plan.blocks.getOrNull(index)
    before == null || after.blocks.getOrNull(index) != before
  }

/**
 * True when an AI rework keeps every locked block at its index in the current plan (F6, D19).
 *
 * Fact indices refer to [WorkoutRecord.plan], so a rework is accepted only if it has a block at
 * every locked index and that block is unchanged. Inserting or removing an earlier block shifts the
 * locked one and is rejected even though `withFrozenBlocks` would restore it by index: the
 * remaining blocks would keep the shifted indices. Unlocked blocks may change freely, including
 * after the last locked one.
 */
fun WorkoutRecord.acceptsRework(reworked: WorkoutPlan): Boolean =
  firstChangedLockedBlock(reworked) == null
