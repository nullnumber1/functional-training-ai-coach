package com.nullnumber1.aifit.widget

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

private val MOSCOW: ZoneId = ZoneId.of("Europe/Moscow")

class WidgetStateMapperTest {
  private val utc = ZoneId.of("UTC")

  @Test
  fun `next workout carries id title blocks and progress flag`() {
    val next =
      record(
        id = "next-1",
        title = "Morning strength",
        status = WorkoutStatus.InProgress,
        kinds = listOf(BlockKind.Warmup, BlockKind.Strength),
      )

    assertEquals(
      WidgetState.Next(
        workoutId = "next-1",
        title = "Morning strength",
        blockKinds = listOf(BlockKind.Warmup, BlockKind.Strength),
        inProgress = true,
        estimatedMinutes = 30,
        exerciseCount = 0,
      ),
      WidgetStateMapper.map(next, record(completedAt = "2026-12-01T08:00:00Z"), today(), utc),
    )
  }

  @Test
  fun `generated next workout is not marked as in progress`() {
    val next = record(id = "next-2", status = WorkoutStatus.Generated)

    assertEquals(
      WidgetState.Next("next-2", "Morning strength", listOf(BlockKind.Strength), false, 30, 0),
      WidgetStateMapper.map(next, null, today(), utc),
    )
  }

  @Test
  fun `next workout carries the planned minutes and counts every exercise in the blocks`() {
    val next =
      record(
        id = "next-details",
        kinds = listOf(BlockKind.Strength),
        items = List(5) { exercise() },
      )

    val state = WidgetStateMapper.map(next, null, today(), utc)

    assertEquals(30, (state as WidgetState.Next).estimatedMinutes)
    assertEquals(5, state.exerciseCount)
  }

  @Test
  fun `exercise count sums the items of every block`() {
    val next =
      record(
        id = "next-many-blocks",
        kinds = listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Mobility),
        items = List(2) { exercise() },
      )

    val state = WidgetStateMapper.map(next, null, today(), utc)

    assertEquals(6, (state as WidgetState.Next).exerciseCount)
  }

  @Test
  fun `a workout of several blocks with the title Run is not a run session`() {
    val run = exercise().copy(exerciseId = "outdoor_run")
    val oneBlock =
      record(
        title = "Run",
        status = WorkoutStatus.InProgress,
        kinds = listOf(BlockKind.Metcon),
        items = listOf(run),
      )
    val severalBlocks =
      record(
        title = "Run",
        status = WorkoutStatus.InProgress,
        kinds = listOf(BlockKind.Warmup, BlockKind.Metcon),
        items = listOf(run),
      )

    fun isRunSession(next: WorkoutRecord) =
      (WidgetStateMapper.map(next, null, today(), utc) as WidgetState.Next).isRunSession

    assertEquals(true, isRunSession(oneBlock))
    assertEquals(false, isRunSession(severalBlocks))
  }

  @Test
  fun `no next workout reports days since the last completed one`() {
    val last = record(completedAt = "2026-12-03T08:00:00Z")

    assertEquals(WidgetState.NoNext(3), WidgetStateMapper.map(null, last, today(), utc))
  }

  @Test
  fun `a completion in the future never reports a negative day count`() {
    val future = record(completedAt = "2026-12-07T08:00:00Z")

    assertEquals(WidgetState.NoNext(0), WidgetStateMapper.map(null, future, today(), utc))
  }

  @Test
  fun `no next workout and no history has no day count`() {
    assertEquals(WidgetState.NoNext(null), WidgetStateMapper.map(null, null, today(), utc))
  }

  @Test
  fun `day count uses the completion date in the requested zone`() {
    val last = record(completedAt = "2026-12-06T23:30:00Z")
    val nextDay = LocalDate.parse("2026-12-07")

    assertEquals(WidgetState.NoNext(0), WidgetStateMapper.map(null, last, nextDay, MOSCOW))
    assertEquals(WidgetState.NoNext(1), WidgetStateMapper.map(null, last, nextDay, utc))
  }

  private fun exercise(): Item =
    Item(
      exerciseId = "synthetic-exercise",
      newExercise = null,
      sets = 3,
      reps = 10,
      timeSec = null,
      distanceM = null,
      calories = null,
      load = null,
      restSec = null,
      note = null,
    )

  private fun today(): LocalDate = LocalDate.parse("2026-12-06")

  private fun record(
    id: String = "workout-1",
    title: String = "Morning strength",
    completedAt: String? = null,
    status: WorkoutStatus =
      if (completedAt == null) WorkoutStatus.Generated else WorkoutStatus.Completed,
    kinds: List<BlockKind> = listOf(BlockKind.Strength),
    items: List<Item> = emptyList(),
  ): WorkoutRecord =
    WorkoutRecord(
      id = id,
      createdAt = Instant.parse("2026-11-30T08:00:00Z"),
      status = status,
      checkin = null,
      plan =
        WorkoutPlan(
          title = title,
          rationale = "Synthetic fixture",
          estimatedMinutes = 30,
          blocks =
            kinds.map { kind ->
              Block(
                kind = kind,
                format = BlockFormat.Sets,
                timer = TimerSpec(null, null, null, null, null, null),
                items = items,
                note = null,
              )
            },
        ),
      promptVersion = 1,
      edits = emptyList(),
      setLogs = emptyList(),
      metconResults = emptyList(),
      feedback =
        if (status == WorkoutStatus.Completed) {
          Feedback(effort = 5, howItWent = null, blockRatings = emptyMap())
        } else {
          null
        },
      completedAt = completedAt?.let(Instant::parse),
    )
}
