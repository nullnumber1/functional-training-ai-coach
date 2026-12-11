package com.nullnumber1.aifit.features.checkin.today

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan

/** Upper bound of a free run, so the For Time clock counts up without ending the session (F18). */
internal const val RUN_TIME_CAP_SEC = 3_600

internal const val RUN_SESSION_TITLE = "Run"

private const val OUTDOOR_RUN_ID = "outdoor_run"
private const val TREADMILL_RUN_ID = "treadmill_run"

/**
 * A session with one run block and no AI generation (F18): a free For Time block whose finish
 * button leads to manual distance and time entry. The exercise follows the place's inventory.
 */
internal fun runSessionPlan(place: Place): WorkoutPlan {
  val hasRoute =
    place.inventory.keys.any { ref ->
      ref is EquipmentRef.BuiltIn && ref.equipment == Equipment.RunningRoute
    }
  val exercise = if (hasRoute) OUTDOOR_RUN_ID else TREADMILL_RUN_ID
  return WorkoutPlan(
    title = RUN_SESSION_TITLE,
    rationale = "",
    estimatedMinutes = RUN_TIME_CAP_SEC / SECONDS_PER_MINUTE,
    blocks =
      listOf(
        Block(
          kind = BlockKind.Metcon,
          format = BlockFormat.ForTime,
          timer = TimerSpec(null, RUN_TIME_CAP_SEC, null, null, null, null),
          items =
            listOf(
              Item(
                exerciseId = exercise,
                newExercise = null,
                sets = 1,
                reps = null,
                timeSec = null,
                distanceM = null,
                calories = null,
                load = null,
                restSec = null,
                note = null,
              ),
            ),
          note = null,
        ),
      ),
  )
}

private const val SECONDS_PER_MINUTE = 60
