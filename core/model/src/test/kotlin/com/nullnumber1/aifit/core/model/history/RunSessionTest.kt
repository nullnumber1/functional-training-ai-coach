package com.nullnumber1.aifit.core.model.history

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/** A run session is one run block; a run inside a larger generated plan is not one. */
class RunSessionTest {

  @Test
  fun `one run block is a run session and carries its logged distance and time`() {
    val record = record(plan = runPlan(), logs = listOf(log(5_200.0, 1_660)))

    assertTrue(record.isRunSession())
    assertEquals(5_200.0, record.runSessionLog()?.distanceM)
    assertEquals(1_660, record.runSessionLog()?.timeSec)
    assertEquals("Run 5.2 km, 27:40", record.runSessionCaption())
  }

  @Test
  fun `a generated plan with several blocks is not a run session`() {
    val generated = record(status = WorkoutStatus.Generated)
    val multiple = record(plan = runPlan().copy(blocks = runPlan().blocks + runPlan().blocks))

    assertFalse(generated.isRunSession())
    assertFalse(multiple.isRunSession())
    assertNull(generated.runSessionCaption())
  }

  @Test
  fun `time without distance still has a layer one caption`() {
    val record = record(plan = runPlan(), logs = listOf(log(null, 1_660)))

    assertEquals("Run 27:40", record.runSessionCaption())
  }

  @Test
  fun `an over one hour run uses hours in its caption`() {
    val record = record(plan = runPlan(), logs = listOf(log(5_200.0, 5_260)))

    assertEquals("Run 5.2 km, 1:27:40", record.runSessionCaption())
  }

  @Test
  fun `the layer one caption stays English under a Russian locale`() {
    val original = Locale.getDefault()
    val record = record(plan = runPlan(), logs = listOf(log(5_200.0, 1_660)))
    try {
      Locale.setDefault(Locale.forLanguageTag("ru-RU"))

      assertEquals("Run 5.2 km, 27:40", record.runSessionCaption())
    } finally {
      Locale.setDefault(original)
    }
  }

  @Test
  fun `a log without distance and time has no caption`() {
    assertNull(record(plan = runPlan(), logs = listOf(log(null, 0))).runSessionCaption())
  }

  private fun log(distanceM: Double?, timeSec: Int) =
    SetLog(0, 0, 0, null, null, timeSec, true, distanceM)

  private fun runPlan() =
    WorkoutPlan(
      "Run",
      "",
      60,
      listOf(
        Block(
          BlockKind.Metcon,
          BlockFormat.ForTime,
          TimerSpec(null, null, null, null, null, null),
          listOf(Item("outdoor_run", null, 1, null, null, null, null, null, null, null)),
          null,
        ),
      ),
    )

  private fun record(
    status: WorkoutStatus = WorkoutStatus.Completed,
    plan: WorkoutPlan = samplePlan("synthetic"),
    logs: List<SetLog> = emptyList(),
  ) =
    WorkoutRecord(
      id = "w1",
      createdAt = Instant.parse("2026-12-11T10:00:00Z"),
      status = status,
      checkin = null,
      plan = plan,
      promptVersion = 1,
      edits = emptyList(),
      setLogs = logs,
      metconResults = emptyList(),
      feedback = if (status == WorkoutStatus.Completed) Feedback(5, "good", emptyMap()) else null,
      completedAt =
        if (status == WorkoutStatus.Completed) Instant.parse("2026-12-11T11:00:00Z") else null,
      placeId = "park",
    )
}
