package com.nullnumber1.aifit.core.model

/**
 * Wall-clock length of a block in seconds, or null when a field its format needs is unset. Shared
 * by [WorkoutValidator] and the timer edit sheet so the two never disagree on arithmetic.
 */
fun timedBlockSeconds(format: BlockFormat, timer: TimerSpec): Int? =
  when (format) {
    BlockFormat.Amrap -> timer.durationSec
    BlockFormat.ForTime -> timer.timeCapSec
    BlockFormat.Emom -> product(timer.intervalSec, timer.rounds)
    BlockFormat.Intervals,
    BlockFormat.Tabata -> intervalSeconds(timer)
    BlockFormat.Sets,
    BlockFormat.Flow -> timer.durationSec
  }

/** Work every round, rest between rounds only (none after the last). */
private fun intervalSeconds(timer: TimerSpec): Int? =
  if (timer.rounds == null || timer.workSec == null || timer.restSec == null) null
  else timer.rounds * timer.workSec + (timer.rounds - 1).coerceAtLeast(0) * timer.restSec

private fun product(a: Int?, b: Int?): Int? = if (a == null || b == null) null else a * b
