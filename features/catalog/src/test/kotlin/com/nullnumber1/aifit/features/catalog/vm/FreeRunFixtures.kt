package com.nullnumber1.aifit.features.catalog.vm

import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.history.FREE_RUN_TITLE
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord

internal const val OUTDOOR_RUN = "outdoor_run"

internal val runLog = SetLog(0, 0, 0, null, null, 1_500, true, 5_000.0)

internal fun runCatalog() =
  FakeCatalog(
    listOf(
      Exercise(
        ExerciseId(OUTDOOR_RUN),
        "Outdoor Run",
        MovementPattern.Cardio,
        listOf(Equipment.RunningRoute),
      ),
    ),
  )

/** A completed run of one block; more [blocks] make it a workout that only contains a run. */
internal fun runRecord(
  id: String,
  day: Int,
  title: String = FREE_RUN_TITLE,
  blocks: Int = 1,
  log: SetLog? = null,
): WorkoutRecord {
  val base = completed(id, "2026-12-${day}T12:00:00Z", *listOfNotNull(log).toTypedArray())
  val block = base.plan.blocks.single()
  val run = block.copy(items = block.items.map { it.copy(exerciseId = OUTDOOR_RUN) })
  return base.copy(
    plan = base.plan.copy(title = title, blocks = listOf(run) + List(blocks - 1) { block }),
  )
}
