package com.nullnumber1.aifit.features.workout.log

import com.nullnumber1.aifit.features.workout.log.SetEditState.Companion.KG_MAX
import com.nullnumber1.aifit.features.workout.log.SetEditState.Companion.KG_MIN
import com.nullnumber1.aifit.features.workout.log.SetEditState.Companion.KG_STEP
import com.nullnumber1.aifit.features.workout.log.SetEditState.Companion.REPS_MAX
import com.nullnumber1.aifit.features.workout.log.SetEditState.Companion.REPS_MIN
import com.nullnumber1.aifit.features.workout.log.SetEditState.Companion.REPS_STEP
import kotlin.math.roundToLong

/** Values edited after a long press on a set; null means "not logged yet". */
data class SetEditState(val kg: Double?, val reps: Int?) {
  companion object {
    const val KG_STEP = 2.5
    const val KG_MIN = 0.0
    const val KG_MAX = 300.0
    const val REPS_STEP = 1
    const val REPS_MIN = 0
    const val REPS_MAX = 100
  }
}

/** Actions of the set edit sheet. Step events use ±1 of the corresponding step. */
sealed interface SetEditEvent {
  data class KgChanged(val kg: Double) : SetEditEvent

  data class RepsChanged(val reps: Int) : SetEditEvent

  data object KgIncremented : SetEditEvent

  data object KgDecremented : SetEditEvent

  data object RepsIncremented : SetEditEvent

  data object RepsDecremented : SetEditEvent
}

/** Pure reducer: weights snap to 2.5 kg in 0..300, reps stay in 0..100. */
object SetEditReducer {
  fun reduce(state: SetEditState, event: SetEditEvent): SetEditState =
    when (event) {
      is SetEditEvent.KgChanged -> state.copy(kg = snapKg(event.kg))
      is SetEditEvent.RepsChanged -> state.copy(reps = clampReps(event.reps))
      SetEditEvent.KgIncremented -> state.copy(kg = snapKg((state.kg ?: KG_MIN) + KG_STEP))
      SetEditEvent.KgDecremented -> state.copy(kg = snapKg((state.kg ?: KG_MIN) - KG_STEP))
      SetEditEvent.RepsIncremented ->
        state.copy(reps = clampReps((state.reps ?: REPS_MIN) + REPS_STEP))
      SetEditEvent.RepsDecremented ->
        state.copy(reps = clampReps((state.reps ?: REPS_MIN) - REPS_STEP))
    }

  private fun snapKg(kg: Double): Double =
    (kg / KG_STEP).roundToLong().times(KG_STEP).coerceIn(KG_MIN, KG_MAX)

  private fun clampReps(reps: Int): Int = reps.coerceIn(REPS_MIN, REPS_MAX)
}
