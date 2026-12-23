package com.nullnumber1.aifit.core.model.history.acceptance

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/**
 * Acceptance of the [WorkoutRecord] status contract (#618): `feedback` and `completedAt` are
 * required for Completed and forbidden for every other status.
 */
class WorkoutRecordStatusAcceptanceTest {

  private val at = Instant.fromEpochMilliseconds(1_000)

  private val nonCompletedStatuses = WorkoutStatus.entries.filter { it != WorkoutStatus.Completed }

  private fun record(): WorkoutRecord =
    WorkoutRecord(
      id = "record-1",
      createdAt = at,
      status = WorkoutStatus.Completed,
      checkin = null,
      plan =
        WorkoutPlan(
          title = "Session",
          rationale = "Because.",
          estimatedMinutes = 40,
          blocks =
            listOf(
              Block(
                BlockKind.Strength,
                BlockFormat.Sets,
                TimerSpec(null, null, null, null, null, null),
                listOf(Item("air_squat", null, 3, 10, null, null, null, null, 60, null)),
                null,
              ),
            ),
        ),
      promptVersion = 1,
      edits = emptyList(),
      setLogs = emptyList(),
      metconResults = emptyList(),
      feedback = Feedback(7, null, emptyMap()),
      completedAt = at,
    )

  private fun nonCompleted(status: WorkoutStatus): WorkoutRecord =
    record().copy(status = status, feedback = null, completedAt = null)

  @Test
  fun `completed accepts feedback and completion time`() {
    val record = record()

    assertEquals(WorkoutStatus.Completed, record.status)
    assertNotNull(record.feedback)
    assertNotNull(record.completedAt)
  }

  @Test
  fun `completed rejects a missing completion time`() {
    val failure = assertFailsWith<IllegalArgumentException> { record().copy(completedAt = null) }

    assertTrue("completedAt" in failure.message.orEmpty(), failure.message)
  }

  @Test
  fun `completed rejects missing feedback`() {
    val failure = assertFailsWith<IllegalArgumentException> { record().copy(feedback = null) }

    assertTrue("feedback" in failure.message.orEmpty(), failure.message)
  }

  @Test
  fun `every non completed status accepts a record without completion metadata`() {
    nonCompletedStatuses.forEach { status ->
      val record = nonCompleted(status)

      assertEquals(status, record.status)
      assertNull(record.feedback)
      assertNull(record.completedAt)
    }
  }

  @Test
  fun `every non completed status rejects feedback`() {
    nonCompletedStatuses.forEach { status ->
      val failure =
        assertFailsWith<IllegalArgumentException> {
          nonCompleted(status).copy(feedback = Feedback(7, null, emptyMap()))
        }

      assertTrue("feedback" in failure.message.orEmpty(), failure.message)
    }
  }

  @Test
  fun `every non completed status rejects a completion time`() {
    nonCompletedStatuses.forEach { status ->
      val failure =
        assertFailsWith<IllegalArgumentException> { nonCompleted(status).copy(completedAt = at) }

      assertTrue("completedAt" in failure.message.orEmpty(), failure.message)
    }
  }
}
