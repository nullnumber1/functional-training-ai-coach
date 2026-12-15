package com.nullnumber1.aifit.features.workout.run.vm

import com.nullnumber1.aifit.core.data.catalog.localizedNames
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseText
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.lockedBlocks
import com.nullnumber1.aifit.core.timer.TimerEngine
import com.nullnumber1.aifit.core.timer.runtime.TimerStatus
import com.nullnumber1.aifit.features.workout.model.PlanUiMapper
import com.nullnumber1.aifit.features.workout.run.ui.RunScreenState
import com.nullnumber1.aifit.features.workout.run.ui.RunUiState

/** Pure assembly of the run screen from a plan, a catalog and the current timer state. */
internal fun buildRunData(
  record: WorkoutRecord,
  exercises: List<Exercise>,
  texts: Map<String, ExerciseText>,
  status: TimerStatus?,
  block: Int,
  counted: Int,
  workoutId: String,
  manualItemIndex: Int? = null,
): RunData {
  val index = block.coerceIn(record.plan.blocks.indices)
  val planBlock = record.plan.blocks[index]
  val (names, englishNames) = localizedNames(exercises, texts)
  val techniqueIds =
    exercises
      .filter { it.instructions.isNotEmpty() || it.images.isNotEmpty() }
      .map { it.id.value }
      .toSet()
  val blockUi =
    PlanUiMapper.map(
        record.plan,
        names,
        record.completedBlocks,
        record.lockedBlocks(),
        englishNames,
      )[index]
  val relevant = RunMapping.relevant(status, workoutId, index)
  val done = doneKeys(record, index)
  val round = relevant?.state?.round
  val timer = RunMapping.timerUi(relevant, planBlock.format, planBlock.timer)
  val itemIndex = RunMapping.shownItemIndex(planBlock, done, round, manualItemIndex)
  val shownItem = itemIndex?.let { planBlock.items.getOrNull(it) }
  val techniqueAvailable =
    shownItem?.takeIf { it.newExercise == null }?.exerciseId?.let { id -> id in techniqueIds }
      ?: false
  return RunData(
    screen =
      RunScreenState.Ready(
        RunUiState(
          title = record.plan.title,
          blockIndex = index,
          blockCount = record.plan.blocks.size,
          block = blockUi,
          timer = timer,
          remainingMinutes =
            RunMapping.remainingMinutes(
              record.plan.blocks,
              index,
              timer.takeIf { RunMapping.isRunning(relevant) },
              record.plan.estimatedMinutes,
            ),
          timerAvailable = TimerEngine.supports(planBlock.format),
          roundsCounted = counted,
          canCountRounds = RunMapping.countsRounds(planBlock.format),
          canFinishEarly =
            planBlock.format == BlockFormat.ForTime && RunMapping.isRunning(relevant),
          isLastBlock = index == record.plan.blocks.lastIndex,
          itemIndex = itemIndex,
          techniqueAvailable = techniqueAvailable,
          restSec = plannedRestSec(planBlock, itemIndex),
        ),
      ),
    rows = RunMapping.setRows(planBlock, blockUi, index, record.setLogs, exercises),
    paging = PagingContext(index, planBlock, done),
  )
}

/** Only sets blocks have a per-exercise Rest action; their timers own rest in other formats. */
private fun plannedRestSec(planBlock: Block, itemIndex: Int?): Int? =
  if (planBlock.format == BlockFormat.Sets) {
    itemIndex?.let { planBlock.items.getOrNull(it)?.restSec ?: 0 }
  } else {
    null
  }

private fun doneKeys(record: WorkoutRecord, index: Int): Set<Pair<Int, Int>> =
  record.setLogs
    .filter { it.blockIndex == index && it.done }
    .map { it.itemIndex to it.setIndex }
    .toSet()
