package com.nullnumber1.aifit.core.ui.label

import kotlin.time.Duration

private const val SECONDS_PER_MINUTE = 60L
private const val MAX_CLOCK_SECONDS = 59L * SECONDS_PER_MINUTE + 59L
private const val NANOS_PER_SECOND = 1_000_000_000L

/** Whole minute/second parts of a countdown, shared by the visual clock and its spoken form. */
data class ClockParts(val minutes: Int, val seconds: Int)

/**
 * Whole minute/second parts of a countdown. A phase is shown as the next whole second while it is
 * anywhere inside that second; only an exact zero reads 00:00. Workouts never last an hour.
 */
fun clockParts(remaining: Duration): ClockParts {
  val nanos = remaining.inWholeNanoseconds
  val totalSeconds = if (nanos <= 0) 0 else (nanos - 1) / NANOS_PER_SECOND + 1
  val capped = totalSeconds.coerceAtMost(MAX_CLOCK_SECONDS)
  return ClockParts(
    minutes = (capped / SECONDS_PER_MINUTE).toInt(),
    seconds = (capped % SECONDS_PER_MINUTE).toInt(),
  )
}

/**
 * Whole minute/second parts of elapsed time. A count-up only shows seconds that have fully passed,
 * so 0.4 s reads 00:00 and 1 s reads 00:01. A negative value reads 00:00; like [clockParts], the
 * clock stops at 59:59 because workouts never last an hour.
 */
fun elapsedClockParts(elapsed: Duration): ClockParts {
  val capped = elapsed.inWholeSeconds.coerceAtLeast(0).coerceAtMost(MAX_CLOCK_SECONDS)
  return ClockParts(
    minutes = (capped / SECONDS_PER_MINUTE).toInt(),
    seconds = (capped % SECONDS_PER_MINUTE).toInt(),
  )
}
