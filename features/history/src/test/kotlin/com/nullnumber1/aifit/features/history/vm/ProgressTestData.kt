package com.nullnumber1.aifit.features.history.vm

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import java.time.ZoneId
import kotlin.time.Clock
import kotlin.time.Instant

internal val progressZone: ZoneId = ZoneId.of("UTC")

internal val progressClock =
  object : Clock {
    override fun now(): Instant = Instant.parse("2026-12-07T12:00:00Z")
  }

private fun item(id: String) = Item(id, null, null, null, null, null, null, null, null, null)

private fun record(
  id: String,
  at: String,
  blocks: List<Block>,
  setLogs: List<SetLog>,
  metcons: List<MetconResult>,
): WorkoutRecord =
  WorkoutRecord(
    id,
    Instant.parse(at),
    WorkoutStatus.Completed,
    null,
    WorkoutPlan("synthetic session", "synthetic rationale", 60, blocks),
    1,
    emptyList(),
    setLogs,
    metcons,
    Feedback(7, null, emptyMap()),
    Instant.parse(at),
    setOf(0),
  )

/** One completed strength session with a single logged, weighted set. */
internal fun weightedWorkout(id: String, at: String, exerciseId: String, kg: Double) =
  record(
    id,
    at,
    listOf(
      Block(
        BlockKind.Strength,
        BlockFormat.Sets,
        TimerSpec(null, null, null, null, null, null),
        listOf(item(exerciseId)),
        null,
      ),
    ),
    listOf(SetLog(0, 0, 0, kg, 5, null, true)),
    emptyList(),
  )

/** Identical setup fields give every record the same metcon key. */
internal fun metconWorkout(id: String, at: String, format: BlockFormat, result: MetconResult) =
  record(
    id,
    at,
    listOf(
      Block(
        BlockKind.Metcon,
        format,
        TimerSpec(null, 300, null, null, null, null),
        listOf(item("burpee")),
        null,
      ),
    ),
    emptyList(),
    listOf(result),
  )
