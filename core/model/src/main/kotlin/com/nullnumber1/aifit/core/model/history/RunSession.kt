package com.nullnumber1.aifit.core.model.history

import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.WorkoutPlan
import java.math.BigDecimal

/** Catalog ids of the run movements (F18); one of them marks the block of a run session. */
val RUN_EXERCISE_IDS: Set<String> = setOf("outdoor_run", "treadmill_run")

/** Place equipment a run exercise needs; null for a movement that is not a run (F18). */
fun runSessionEquipment(exerciseId: String): Equipment? =
  when (exerciseId) {
    "outdoor_run" -> Equipment.RunningRoute
    "treadmill_run" -> Equipment.Treadmill
    else -> null
  }

/**
 * A run session is a separate workout of one run block (F18). Generated workouts with a run inside
 * a larger plan are deliberately not run sessions: they keep several blocks.
 */
fun WorkoutPlan.isRunSession(): Boolean =
  blocks.size == 1 && blocks[0].items.size == 1 && blocks[0].items[0].exerciseId in RUN_EXERCISE_IDS

fun WorkoutRecord.isRunSession(): Boolean = status != WorkoutStatus.Generated && plan.isRunSession()

/** The first done run log with a positive distance or time; one of them may still be missing. */
fun WorkoutRecord.runSessionLog(): SetLog? {
  if (!isRunSession()) return null
  return setLogs.firstOrNull { log ->
    log.done && ((log.distanceM ?: 0.0) > 0 || (log.timeSec ?: 0) > 0)
  }
}

/** Clock of a run: `m:ss` below an hour, `h:mm:ss` from one hour on (F18). */
fun formatRunClock(totalSeconds: Int): String {
  val hours = totalSeconds / SECONDS_PER_HOUR
  val minutes = totalSeconds % SECONDS_PER_HOUR / SECONDS_PER_MINUTE
  val seconds = (totalSeconds % SECONDS_PER_MINUTE).toString().padStart(2, '0')
  return if (hours == 0) "$minutes:$seconds"
  else "$hours:${minutes.toString().padStart(2, '0')}:$seconds"
}

/**
 * Layer-1 caption of a run session, for example `Run 5.2 km, 27:40` (requirements 5.3). AI-facing
 * text stays in English and locale-independent; user-facing captions use resources in UI modules.
 */
fun WorkoutRecord.runSessionCaption(): String? {
  val log = runSessionLog() ?: return null
  val distance =
    log.distanceM
      ?.takeIf { it > 0 }
      ?.let { meters ->
        BigDecimal.valueOf(meters / METERS_PER_KM).stripTrailingZeros().toPlainString()
      }
  val time = log.timeSec?.takeIf { it > 0 }?.let(::formatRunClock)
  return listOfNotNull(
      distance?.let { "Run $it km" },
      time?.let { if (distance == null) "Run $it" else it },
    )
    .joinToString(", ")
    .takeIf(String::isNotEmpty)
}

private const val SECONDS_PER_MINUTE = 60
private const val SECONDS_PER_HOUR = 3_600
private const val METERS_PER_KM = 1_000.0
