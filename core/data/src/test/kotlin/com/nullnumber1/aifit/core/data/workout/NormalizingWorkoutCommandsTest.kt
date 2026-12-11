package com.nullnumber1.aifit.core.data.workout

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.EditSource
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest

/**
 * Each write path is checked at the point where it hands values to storage. Room's own converters
 * truncate time on write, so assertions on records read back cannot distinguish normalized input
 * from a raw one; the recording delegate makes the boundary observable.
 */
class NormalizingWorkoutCommandsTest {
  private val delegate = RecordingCommands()
  private val commands = NormalizingWorkoutCommands(delegate)

  private val nanos = Instant.parse("2026-12-05T09:00:00.123456789Z")
  private val millis = Instant.parse("2026-12-05T09:00:00.123Z")

  @Test
  fun `createGenerated passes millisecond precision to storage`() = runTest {
    commands.createGenerated(plan(), null, 1, nanos)

    assertEquals(millis, delegate.createdAt)
  }

  @Test
  fun `applyEdit passes millisecond precision to storage`() = runTest {
    commands.applyEdit("r", edit(nanos))

    assertEquals(millis, delegate.edit?.at)
  }

  @Test
  fun `complete passes millisecond precision to storage`() = runTest {
    commands.complete("r", Feedback(7, null, emptyMap()), nanos)

    assertEquals(millis, delegate.completedAt)
  }

  @Test
  fun `restart is passed through to storage`() = runTest {
    commands.restart("r")

    assertEquals("r", delegate.restartedId)
  }

  @Test
  fun `replaceAll passes millisecond precision of records and edits to storage`() = runTest {
    commands.replaceAll(listOf(record()))

    val stored = delegate.records!!.single()
    assertEquals(millis, stored.createdAt)
    assertEquals(millis, stored.completedAt)
    assertEquals(millis, stored.edits.single().at)
  }

  private fun plan() =
    WorkoutPlan(
      title = "Synthetic plan",
      rationale = "Synthetic rationale.",
      estimatedMinutes = 40,
      blocks =
        listOf(
          Block(
            kind = BlockKind.Metcon,
            format = BlockFormat.Amrap,
            timer = TimerSpec(600, null, null, null, null, null),
            items = emptyList(),
            note = null,
          ),
        ),
    )

  private fun edit(at: Instant) = Edit(at, EditSource.Manual, null, plan(), plan())

  private fun record() =
    WorkoutRecord(
      id = "r",
      createdAt = nanos,
      status = WorkoutStatus.Completed,
      checkin = null,
      plan = plan(),
      promptVersion = 1,
      edits = listOf(edit(nanos)),
      setLogs = emptyList(),
      metconResults = emptyList(),
      feedback = Feedback(7, null, emptyMap()),
      completedAt = nanos,
    )
}

/** Records what actually reaches storage without going through Room's truncating converters. */
private class RecordingCommands : WorkoutCommands {
  var createdAt: Instant? = null
  var edit: Edit? = null
  var completedAt: Instant? = null
  var records: List<WorkoutRecord>? = null
  var restartedId: String? = null

  override suspend fun createGenerated(
    plan: WorkoutPlan,
    checkin: Checkin?,
    promptVersion: Int,
    at: Instant,
    placeId: String?,
  ): String {
    createdAt = at
    return "r"
  }

  override suspend fun applyEdit(id: String, edit: Edit) {
    this.edit = edit
  }

  override suspend fun start(id: String) = Unit

  override suspend fun markBlockCompleted(id: String, blockIndex: Int) = Unit

  override suspend fun logSet(id: String, log: SetLog) = Unit

  override suspend fun saveMetconResult(id: String, result: MetconResult) = Unit

  override suspend fun complete(id: String, feedback: Feedback, at: Instant) {
    completedAt = at
  }

  override suspend fun cancel(id: String) = Unit

  override suspend fun restart(id: String) {
    restartedId = id
  }

  override suspend fun delete(id: String) = Unit

  override suspend fun replaceAll(records: List<WorkoutRecord>) {
    this.records = records
  }
}
