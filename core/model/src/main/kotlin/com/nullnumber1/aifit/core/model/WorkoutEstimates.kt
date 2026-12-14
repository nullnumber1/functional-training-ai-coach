package com.nullnumber1.aifit.core.model

/**
 * Rough wall-clock estimate of a block in seconds. Timed formats use [timedBlockSeconds]; sets and
 * flow use their timer duration when present, otherwise the sum over items of `sets × (work +
 * rest + [TRANSITION_SECONDS])`. A rep costs [SECONDS_PER_REP], a calorie [SECONDS_PER_CALORIE] and
 * a meter [SECONDS_PER_METER]; the first dose present wins. A block with no usable timing
 * contributes zero.
 */
fun Block.estimatedSeconds(): Int =
  when (format) {
    BlockFormat.Sets,
    BlockFormat.Flow ->
      timer.durationSec
        ?: items.sumOf { item ->
          val sets = item.sets ?: 1
          val work = itemWorkSeconds(item)
          sets * (work + (item.restSec ?: 0) + TRANSITION_SECONDS)
        }
    BlockFormat.Amrap,
    BlockFormat.ForTime,
    BlockFormat.Emom,
    BlockFormat.Intervals,
    BlockFormat.Tabata -> timedBlockSeconds(format, timer) ?: 0
  }

/**
 * Time dose first, then reps, calories and distance: a more specific dose means a better estimate.
 */
private fun itemWorkSeconds(item: Item): Int =
  item.timeSec
    ?: item.reps?.times(SECONDS_PER_REP)
    ?: item.calories?.times(SECONDS_PER_CALORIE)
    ?: item.distanceM?.let { (it * SECONDS_PER_METER).toInt() }
    ?: 0

/** A controlled-tempo strength repetition, about three seconds including its eccentric phase. */
private const val SECONDS_PER_REP = 3

/** Rowing and air-bike pace of roughly 12 kcal per minute gives five seconds per calorie. */
private const val SECONDS_PER_CALORIE = 5

/** About five minutes per kilometre; a meter therefore costs 0.3 s. */
private const val SECONDS_PER_METER = 0.3

/** Moving between items and setting up the next one, once per set. */
private const val TRANSITION_SECONDS = 15
