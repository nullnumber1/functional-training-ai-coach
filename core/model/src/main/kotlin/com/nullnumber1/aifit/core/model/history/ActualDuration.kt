package com.nullnumber1.aifit.core.model.history

import kotlin.math.round

private const val SECONDS_PER_MINUTE = 60.0
private const val MIN_DURATION_MIN = 1

/**
 * Measured length of a session in whole minutes, at least one. The plan estimate is never a
 * substitute: a record saved before [WorkoutRecord.startedAt] existed, or one that never finished,
 * has no measured duration.
 */
fun WorkoutRecord.actualDurationMinutes(): Int? = startedAt?.let { started ->
  completedAt?.let { finished ->
    round((finished - started).inWholeSeconds / SECONDS_PER_MINUTE)
      .toInt()
      .coerceAtLeast(MIN_DURATION_MIN)
  }
}
