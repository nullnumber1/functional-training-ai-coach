package com.nullnumber1.aifit.core.model

/**
 * Rough wall-clock estimate of a block in seconds. Timed formats use [timedBlockSeconds]; sets and
 * flow use their timer duration when present, otherwise the sum over items of `sets × (work +
 * rest)`, where a rep costs three seconds. A block with no usable timing contributes zero.
 */
fun Block.estimatedSeconds(): Int =
  when (format) {
    BlockFormat.Sets,
    BlockFormat.Flow ->
      timer.durationSec
        ?: items.sumOf { item ->
          val work = item.timeSec ?: (item.reps ?: 0) * SECONDS_PER_REP
          (item.sets ?: 1) * (work + (item.restSec ?: 0))
        }
    BlockFormat.Amrap,
    BlockFormat.ForTime,
    BlockFormat.Emom,
    BlockFormat.Intervals,
    BlockFormat.Tabata -> timedBlockSeconds(format, timer) ?: 0
  }

private const val SECONDS_PER_REP = 3
