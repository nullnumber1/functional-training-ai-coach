package com.nullnumber1.aifit.features.workout.edit

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.round

/**
 * One stepper press: moves [current] by [delta] and keeps the result in [min]..[max], the bounds
 * the validator accepts. An off-grid value snaps to the step grid on the way, so a step never gets
 * stuck. A value outside the bounds is pulled into them by a press towards the range and left alone
 * by a press away from it; it never jumps the opposite way.
 */
internal fun stepWithin(current: Int, delta: Int, min: Int, max: Int): Int =
  stepWithin(current.toDouble(), delta.toDouble(), min.toDouble(), max.toDouble()).toInt()

/** [stepWithin] for kilograms; see the [Int] overload. */
internal fun stepWithin(current: Double, delta: Double, min: Double, max: Double): Double {
  if (delta == 0.0) return current
  val step = abs(delta)
  val units = current / step
  val aligned =
    when {
      abs(units - round(units)) < GRID_EPSILON -> round(units) * step
      delta > 0 -> floor(units) * step
      else -> ceil(units) * step
    }
  return when {
    current > max && delta > 0 -> current
    current < min && delta < 0 -> current
    else -> (aligned + delta).coerceIn(min, max)
  }
}

private const val GRID_EPSILON = 1e-9
