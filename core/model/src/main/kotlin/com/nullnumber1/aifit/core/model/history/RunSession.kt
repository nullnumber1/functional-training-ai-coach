package com.nullnumber1.aifit.core.model.history

import com.nullnumber1.aifit.core.model.WorkoutPlan
import java.math.BigDecimal

/** Catalog ids of the run movements (F18); one of them marks the block of a run session. */
val RUN_EXERCISE_IDS: Set<String> = setOf("outdoor_run", "treadmill_run")

/**
 * A run session is a separate workout of one run block (F18). Generated workouts with a run inside
 * a larger plan are deliberately not run sessions: they keep several blocks.
 */
fun WorkoutPlan.isRunSession(): Boolean =
  blocks.size == 1 && blocks[0].items.size == 1 && blocks[0].items[0].exerciseId in RUN_EXERCISE_IDS

fun WorkoutRecord.isRunSession(): Boolean = status != WorkoutStatus.Generated && plan.isRunSession()

/** The first done run log with both values; a partially entered fact is not a result. */
fun WorkoutRecord.runSessionLog(): SetLog? {
  if (!isRunSession()) return null
  return setLogs.firstOrNull { log ->
    val distance = log.distanceM
    val time = log.timeSec
    log.done && distance != null && time != null && distance > 0 && time > 0
  }
}

/**
 * Layer-1 caption of a run session, for example `Run 5.2 km, 27:40` (requirements 5.3). AI-facing
 * text stays in English; user-facing captions are assembled from resources in the UI modules.
 */
fun WorkoutRecord.runSessionCaption(): String? {
  val log = runSessionLog() ?: return null
  // runSessionLog only returns a fact with both values present.
  val distance = checkNotNull(log.distanceM)
  val time = checkNotNull(log.timeSec)
  val km = BigDecimal.valueOf(distance / 1_000.0).stripTrailingZeros().toPlainString()
  val minutes = time / 60
  val seconds = (time % 60).toString().padStart(2, '0')
  return "Run $km km, $minutes:$seconds"
}
