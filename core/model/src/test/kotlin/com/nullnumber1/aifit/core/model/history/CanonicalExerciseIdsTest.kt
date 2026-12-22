package com.nullnumber1.aifit.core.model.history

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

private const val MERGED = "Running_Treadmill"
private const val CURRENT = "treadmill_run"

class CanonicalExerciseIdsTest {
  private val suggested =
    NewExercise("Bear crawl", MovementPattern.Core, listOf(Equipment.Kettlebell), "On all fours")

  @Test
  fun `a merged id becomes the current one in the plan and in every edit`() {
    // The whole records are compared, so nothing but the ids may differ.
    assertEquals(record(CURRENT), record(MERGED).withCanonicalExerciseIds())
  }

  @Test
  fun `a record with current ids does not change`() {
    assertEquals(record(CURRENT), record(CURRENT).withCanonicalExerciseIds())
  }

  @Test
  fun `a merged id is replaced at every position of every block`() {
    val ids =
      plan("today", MERGED).withCanonicalExerciseIds().blocks.map { block ->
        block.items.map { it.exerciseId }
      }

    assertEquals(
      listOf(
        listOf("treadmill_run", "barbell_back_squat", "treadmill_run"),
        listOf(null, "treadmill_run"),
      ),
      ids,
    )
  }

  @Test
  fun `an exercise without an id keeps its description`() {
    val item = plan("today", MERGED).withCanonicalExerciseIds().blocks[1].items[0]

    assertNull(item.exerciseId)
    assertEquals(suggested, item.newExercise)
  }

  private fun record(running: String): WorkoutRecord =
    WorkoutRecord(
      id = "workout-1",
      createdAt = Instant.parse("2026-12-05T09:00:00Z"),
      status = WorkoutStatus.InProgress,
      checkin = null,
      plan = plan("today", running),
      promptVersion = 7,
      edits =
        listOf(
          edit("2026-12-05T09:10:00Z", plan("one", running), plan("two", running)),
          edit("2026-12-05T09:20:00Z", plan("two", running), plan("today", running)),
        ),
      setLogs = listOf(SetLog(0, 0, 0, 40.0, 5, null, true)),
      metconResults = emptyList(),
      feedback = null,
      completedAt = null,
    )

  private fun edit(at: String, before: WorkoutPlan, after: WorkoutPlan): Edit =
    Edit(
      at = Instant.parse(at),
      source = EditSource.Manual,
      feedbackText = null,
      before = before,
      after = after,
    )

  /** Two blocks with [running] at the start, in the middle of the plan and at its end. */
  private fun plan(title: String, running: String): WorkoutPlan =
    WorkoutPlan(
      title = title,
      rationale = "Run and lift.",
      estimatedMinutes = 45,
      blocks =
        listOf(
          Block(
            kind = BlockKind.Strength,
            format = BlockFormat.Sets,
            timer = TimerSpec(null, null, null, null, null, null),
            items =
              listOf(
                item(running, sets = 1, reps = 1, note = "Easy pace"),
                item("barbell_back_squat", sets = 3, reps = 5, load = Load(60.0, null, null)),
                item(running, sets = 2, reps = 4, load = Load(null, 7.0, null)),
              ),
            note = "Rest as needed",
          ),
          Block(
            kind = BlockKind.Metcon,
            format = BlockFormat.Amrap,
            timer = TimerSpec(600, null, null, null, null, null),
            items =
              listOf(
                item(null, sets = null, reps = 12, newExercise = suggested),
                item(running, sets = null, reps = 8, note = "Fast"),
              ),
            note = null,
          ),
        ),
    )

  private fun item(
    id: String?,
    sets: Int?,
    reps: Int,
    load: Load? = null,
    note: String? = null,
    newExercise: NewExercise? = null,
  ): Item =
    Item(
      exerciseId = id,
      newExercise = newExercise,
      sets = sets,
      reps = reps,
      timeSec = null,
      distanceM = null,
      calories = null,
      load = load,
      restSec = 90,
      note = note,
    )
}
