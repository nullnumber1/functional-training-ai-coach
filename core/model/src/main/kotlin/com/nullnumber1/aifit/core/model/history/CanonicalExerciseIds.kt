package com.nullnumber1.aifit.core.model.history

import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.resolveExerciseId

/**
 * Rewrites merged catalog ids of a stored workout to the kept id. Applied once when a record is
 * read, so every consumer sees one movement and no consumer has to know the alias list.
 */
fun WorkoutRecord.withCanonicalExerciseIds(): WorkoutRecord =
  copy(
    plan = plan.withCanonicalExerciseIds(),
    edits =
      edits.map { edit ->
        edit.copy(
          before = edit.before.withCanonicalExerciseIds(),
          after = edit.after.withCanonicalExerciseIds(),
        )
      },
  )

/** Every plan position points at a current catalog id. */
fun WorkoutPlan.withCanonicalExerciseIds(): WorkoutPlan =
  copy(
    blocks =
      blocks.map { block ->
        block.copy(
          items =
            block.items.map { item ->
              val id = item.exerciseId
              if (id == null) item else item.copy(exerciseId = resolveExerciseId(id))
            },
        )
      },
  )
