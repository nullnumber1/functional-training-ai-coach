package com.nullnumber1.aifit.features.history.list

import com.nullnumber1.aifit.core.model.BlockKind
import java.time.YearMonth

/**
 * Splits rows into month sections without reordering them: the first appearance of a month and the
 * rows inside it keep the order supplied by the host (newest first).
 */
fun groupByMonth(rows: List<HistoryRowUi>): List<Pair<YearMonth, List<HistoryRowUi>>> =
  rows.groupBy { YearMonth.from(it.date) }.toList()

private val kindPriority =
  listOf(BlockKind.Strength, BlockKind.Metcon, BlockKind.Mobility, BlockKind.Warmup)

/**
 * Kind that represents a workout in the list: the main work, not the warm-up that nearly every
 * workout starts with. Null when the plan has no blocks.
 */
fun mainKind(kinds: List<BlockKind>): BlockKind? = kindPriority.firstOrNull { it in kinds }
