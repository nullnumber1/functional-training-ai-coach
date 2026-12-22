package com.nullnumber1.aifit.core.model.history

import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import java.math.BigDecimal

/**
 * Catalog ids of the run movements (F18); one of them marks the block of a run session.
 * `Running_Treadmill` is the id of a merged duplicate: older plans still reference it.
 */
val RUN_EXERCISE_IDS: Set<String> = setOf("outdoor_run", "treadmill_run", "Running_Treadmill")

/**
 * Title that a free run stores (F18). It stays in English and does not follow the app language:
 * stored records and AI requests rely on it. A run from the coach has its own title.
 */
const val FREE_RUN_TITLE = "Run"

/**
 * Every catalog id whose result is a distance and a time: the run movements above and the ones that
 * are runs in a debrief but do not make a run session (F19). Ids are listed exactly, because a
 * substring would also match crunches and runner's stretch.
 */
private val RUN_RESULT_EXERCISE_IDS: Set<String> =
  RUN_EXERCISE_IDS + setOf("air_runner_run", "Trail_Running_Walking")

/** True for a plan item that is recorded as a run, with or without a planned distance (F19). */
fun Item.isRun(): Boolean = exerciseId in RUN_RESULT_EXERCISE_IDS

/**
 * How many times the plan repeats a run item: its sets, else the rounds of the block [timer], else
 * once. The planned total of a run is its dose times this number, in the debrief request and in the
 * debrief review alike.
 */
fun Item.runRepeats(timer: TimerSpec): Int = (sets ?: timer.rounds ?: 1).coerceAtLeast(1)

/** Place equipment a run exercise needs; null for a movement that is not a run (F18). */
fun runSessionEquipment(exerciseId: String): Equipment? =
  when (exerciseId) {
    "outdoor_run" -> Equipment.RunningRoute
    "treadmill_run",
    "Running_Treadmill" -> Equipment.Treadmill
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
 * Parses a clock written as `m:ss` (or `h:mm:ss` from one hour on) into whole seconds; the inverse
 * of [formatRunClock]. Empty text, a plain number, a missing separator and any out-of-range part
 * are not clocks, so they read as null. The run log and the debrief editor share this rule.
 */
fun parseRunClock(text: String): Int? {
  val trimmed = text.trim()
  val long = LONG_CLOCK_PATTERN.matchEntire(trimmed)
  val clock = CLOCK_PATTERN.matchEntire(trimmed)
  return when {
    long != null -> {
      val (hours, minutes, seconds) = long.destructured
      hours.toInt() * SECONDS_PER_HOUR + minutes.toInt() * SECONDS_PER_MINUTE + seconds.toInt()
    }
    clock != null ->
      clock.groupValues[1].toIntOrNull()?.let { minutes ->
        clock.groupValues[2].toIntOrNull()?.let { seconds ->
          minutes * SECONDS_PER_MINUTE + seconds
        }
      }
    else -> null
  }
}

private val CLOCK_PATTERN = Regex("(\\d{1,3}):([0-5]?\\d)")
private val LONG_CLOCK_PATTERN = Regex("""(\d{1,2}):([0-5]\d):([0-5]\d)""")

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
