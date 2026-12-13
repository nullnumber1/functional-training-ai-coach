package com.nullnumber1.aifit.core.model.history.summary

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import kotlin.time.Instant

/**
 * Catalog position; all fields required by the response contract are filled with synthetic data.
 */
internal fun exerciseItem(id: String): Item =
  Item(
    exerciseId = id,
    newExercise = null,
    sets = 3,
    reps = 5,
    timeSec = null,
    distanceM = null,
    calories = null,
    load = null,
    restSec = null,
    note = null,
  )

/** Position with a movement that is not in the catalog yet. */
internal fun newExerciseItem(pattern: MovementPattern): Item =
  Item(
    exerciseId = null,
    newExercise = NewExercise("synthetic movement", pattern, emptyList(), "synthetic"),
    sets = 3,
    reps = 5,
    timeSec = null,
    distanceM = null,
    calories = null,
    load = null,
    restSec = null,
    note = null,
  )

/** One strength block with the given positions; indices are their order in [items]. */
internal fun planOf(vararg items: Item): WorkoutPlan =
  WorkoutPlan(
    title = "synthetic session",
    rationale = "synthetic rationale",
    estimatedMinutes = 60,
    blocks =
      listOf(
        Block(
          kind = BlockKind.Strength,
          format = BlockFormat.Sets,
          timer = TimerSpec(null, null, null, null, null, null),
          items = items.toList(),
          note = null,
        ),
      ),
  )

internal fun setLog(
  blockIndex: Int = 0,
  itemIndex: Int = 0,
  setIndex: Int = 0,
  kg: Double? = 50.0,
  reps: Int? = 5,
  timeSec: Int? = null,
  distanceM: Double? = null,
  done: Boolean = true,
): SetLog = SetLog(blockIndex, itemIndex, setIndex, kg, reps, timeSec, done, distanceM)

internal fun timer(
  durationSec: Int? = null,
  timeCapSec: Int? = null,
  intervalSec: Int? = null,
  workSec: Int? = null,
  restSec: Int? = null,
  rounds: Int? = null,
): TimerSpec = TimerSpec(durationSec, timeCapSec, intervalSec, workSec, restSec, rounds)

internal fun metconItem(
  exerciseId: String? = null,
  exerciseName: String? = null,
  reps: Int? = null,
  distanceM: Int? = null,
  calories: Int? = null,
  timeSec: Int? = null,
  load: Load? = null,
): Item =
  Item(
    exerciseId = exerciseId,
    newExercise =
      exerciseName?.let { NewExercise(it, MovementPattern.Cardio, emptyList(), "synthetic") },
    sets = null,
    reps = reps,
    timeSec = timeSec,
    distanceM = distanceM,
    calories = calories,
    load = load,
    restSec = null,
    note = null,
  )

internal fun metconBlock(
  format: BlockFormat,
  timer: TimerSpec = timer(),
  vararg items: Item,
): Block = Block(BlockKind.Metcon, format, timer, items.toList(), null)

internal fun planOfBlocks(vararg blocks: Block): WorkoutPlan =
  WorkoutPlan("synthetic session", "synthetic rationale", 60, blocks.toList())

internal fun metconResult(
  blockIndex: Int,
  rounds: Int? = null,
  extraReps: Int? = null,
  timeSec: Int? = null,
  cappedOut: Boolean = false,
): MetconResult = MetconResult(blockIndex, rounds, extraReps, timeSec, cappedOut)

internal fun completedRecord(
  id: String,
  at: String,
  plan: WorkoutPlan = planOf(exerciseItem("squat")),
  logs: List<SetLog> = emptyList(),
  metconResults: List<MetconResult> = emptyList(),
): WorkoutRecord =
  WorkoutRecord(
    id = id,
    createdAt = Instant.parse(at),
    status = WorkoutStatus.Completed,
    checkin = null,
    plan = plan,
    promptVersion = 1,
    edits = emptyList(),
    setLogs = logs,
    metconResults = metconResults,
    feedback = Feedback(5, null, emptyMap()),
    completedAt = Instant.parse(at),
  )

internal fun unfinishedRecord(
  status: WorkoutStatus,
  id: String = "unfinished",
  plan: WorkoutPlan = planOf(exerciseItem("squat")),
  metconResults: List<MetconResult> = emptyList(),
): WorkoutRecord =
  WorkoutRecord(
    id = id,
    createdAt = Instant.parse("2026-12-01T10:00:00Z"),
    status = status,
    checkin = null,
    plan = plan,
    promptVersion = 1,
    edits = emptyList(),
    setLogs = listOf(setLog(kg = 999.0, reps = 99)),
    metconResults = metconResults,
    feedback = null,
    completedAt = null,
  )
