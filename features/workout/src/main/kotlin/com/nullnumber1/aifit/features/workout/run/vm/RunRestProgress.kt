package com.nullnumber1.aifit.features.workout.run.vm

import androidx.lifecycle.SavedStateHandle
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.history.WorkoutRecord

/**
 * Finished rests per item of one Sets block: the progress signal of the hero pager during a run
 * (#439). A rest that ran out or was skipped counts as one set of the item it was started for. No
 * fact is written: logging stays out of the workout (D1), so these counts live only in saved state
 * and never reach the set rows or the debrief.
 */
internal data class RestCounts(val block: Int? = null, val items: List<Int> = emptyList()) {
  /** Counts of [block]; counts kept for another block never apply to it. */
  fun of(block: Int): List<Int> = if (this.block == block) items else emptyList()
}

/**
 * A rest started from the Rest action. It counts for the block and item shown when Rest was tapped,
 * not for the page shown when it ends. Block, item and [startedAtMs] are its identity: it is
 * consumed when counted, so a re-emitted, rotated or restored Finished status never counts it
 * again. [armed] turns true once the timer reported this rest running.
 *
 * [priorRunStartedAtNanos] is the identity of the timer run shown when Rest was tapped. That run
 * may leave a Finished status behind, and it is not this rest: a Finished status of the same run
 * never counts, even after process death before the first Running status. Any other run is this
 * rest (or a later one), so its Finished status counts once.
 */
internal data class PendingRest(
  val block: Int,
  val item: Int,
  val startedAtMs: Long,
  val armed: Boolean = false,
  val priorRunStartedAtNanos: Long? = null,
)

/** Rest counts and the pending rest together, so a rollback restores both at once. */
internal data class RestProgress(
  val counts: RestCounts = RestCounts(),
  val pending: PendingRest? = null,
)

/**
 * Saved-state storage of [RestProgress], next to the shown page, for rotation and process death.
 */
internal class RestProgressStore(private val savedState: SavedStateHandle) {
  fun load(): RestProgress {
    val block = savedState.get<Int>(KEY_COUNTS_BLOCK)
    val counts = savedState.get<IntArray>(KEY_COUNTS)?.toList().orEmpty()
    val pending =
      savedState
        .get<LongArray>(KEY_PENDING)
        ?.takeIf { it.size == PENDING_FIELDS }
        ?.let {
          PendingRest(
            block = it[0].toInt(),
            item = it[1].toInt(),
            startedAtMs = it[2],
            armed = it[PENDING_ARMED] != 0L,
            priorRunStartedAtNanos = it[PENDING_PRIOR_RUN].takeIf { run -> run != NO_RUN },
          )
        }
    return RestProgress(RestCounts(block, if (block == null) emptyList() else counts), pending)
  }

  fun save(progress: RestProgress) {
    val counts = progress.counts
    if (counts.block == null) {
      savedState.remove<Int>(KEY_COUNTS_BLOCK)
      savedState.remove<IntArray>(KEY_COUNTS)
    } else {
      savedState[KEY_COUNTS_BLOCK] = counts.block
      savedState[KEY_COUNTS] = counts.items.toIntArray()
    }
    val pending = progress.pending
    if (pending == null) {
      savedState.remove<LongArray>(KEY_PENDING)
    } else {
      savedState[KEY_PENDING] =
        longArrayOf(
          pending.block.toLong(),
          pending.item.toLong(),
          pending.startedAtMs,
          if (pending.armed) 1L else 0L,
          pending.priorRunStartedAtNanos ?: NO_RUN,
        )
    }
  }

  private companion object {
    const val KEY_COUNTS_BLOCK = "run_rest_counts_block"
    const val KEY_COUNTS = "run_rest_counts"
    const val KEY_PENDING = "run_rest_pending"
    const val PENDING_FIELDS = 5
    const val PENDING_ARMED = 3
    const val PENDING_PRIOR_RUN = 4

    /** Elapsed-clock values are never negative, so this marks a pending rest without one. */
    const val NO_RUN = -1L
  }
}

/** Result of one counted rest: the new counts and whether this rest completed its item. */
internal data class CountedRest(val counts: RestCounts, val completed: Boolean)

/**
 * Adds one finished rest of [item] in [plan] at [block]. The count is capped at the item's planned
 * sets, so a rest on a complete item changes nothing; [CountedRest.completed] is true only when
 * this rest brought the item to its planned sets.
 */
internal fun countRest(counts: RestCounts, block: Int, plan: Block, item: Int): CountedRest {
  val current = counts.of(block)
  val items = List(plan.items.size) { current.getOrElse(it) { 0 } }
  val planned = plan.items.getOrNull(item)?.sets?.coerceAtLeast(0) ?: 0
  val before = items.getOrElse(item) { planned }
  val after = (before + 1).coerceAtMost(planned)
  val updated = items.mapIndexed { index, count -> if (index == item) after else count }
  return CountedRest(RestCounts(block, updated), completed = before < planned && after == planned)
}

/**
 * Sets of [block] that are done during a run: logged sets from an earlier attempt or an older
 * workout, together with the finished rests of [counts] (#439). A count of N marks the first N sets
 * of its item. This is the single progress signal of the hero, the paging check and the technique
 * button; the set rows keep showing logs only.
 */
internal fun runProgress(
  record: WorkoutRecord,
  block: Int,
  counts: RestCounts,
): Set<Pair<Int, Int>> {
  val logged =
    record.setLogs.filter { it.blockIndex == block && it.done }.map { it.itemIndex to it.setIndex }
  val rested = counts.of(block).flatMapIndexed { item, count -> (0 until count).map { item to it } }
  return (logged + rested).toSet()
}
