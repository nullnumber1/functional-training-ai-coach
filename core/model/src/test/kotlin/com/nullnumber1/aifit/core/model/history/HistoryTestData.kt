package com.nullnumber1.aifit.core.model.history

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan

/** Minimal but complete plan; all fields are required by the model response contract. */
internal fun samplePlan(title: String): WorkoutPlan =
  WorkoutPlan(
    title = title,
    rationale = "Full body session for the gym.",
    estimatedMinutes = 60,
    blocks =
      listOf(
        Block(
          kind = BlockKind.Strength,
          format = BlockFormat.Sets,
          timer = TimerSpec(null, null, null, null, null, null),
          items =
            listOf(
              Item(
                exerciseId = "barbell_back_squat",
                newExercise = null,
                sets = 3,
                reps = 5,
                timeSec = null,
                distanceM = null,
                calories = null,
                load = Load(60.0, null, null),
                restSec = 120,
                note = null,
              ),
            ),
          note = null,
        ),
      ),
  )
