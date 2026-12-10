package com.nullnumber1.aifit.features.workout.model

import com.nullnumber1.aifit.core.model.WorkoutPlan

/**
 * Turns an immutable AI plan into the display model shared by preview and run screens. The plan and
 * the two index sets stay untouched: a locked block has recorded facts and cannot be edited (F6).
 */
object PlanUiMapper {
  fun map(
    plan: WorkoutPlan,
    names: Map<String, String>,
    completed: Set<Int>,
    locked: Set<Int>,
    englishNames: Map<String, String> = emptyMap(),
  ): List<BlockUi> =
    plan.blocks.mapIndexed { blockIndex, block ->
      BlockUi(
        index = blockIndex,
        kind = block.kind,
        format = block.format,
        timer = block.timer,
        items =
          block.items.mapIndexed { itemIndex, item ->
            val proposed = item.newExercise
            val id = item.exerciseId
            val name = proposed?.name ?: id?.let { names[it] ?: it }.orEmpty()
            val english = proposed?.name ?: id?.let { englishNames[it] }
            ItemUi(
              index = itemIndex,
              name = name,
              item = item,
              suggestion = proposed != null,
              nameEnglish = english?.takeIf { it.isNotEmpty() && it != name },
            )
          },
        note = block.note,
        completed = blockIndex in completed,
        locked = blockIndex in locked,
      )
    }
}
