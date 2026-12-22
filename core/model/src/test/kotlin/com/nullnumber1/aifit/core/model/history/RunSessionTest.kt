package com.nullnumber1.aifit.core.model.history

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Equipment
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
  fun `a run repeats by its sets, then by the timer rounds, and at least once`() {
    val run = Item("outdoor_run", null, null, null, null, 400, null, null, null, null)
    val timer = TimerSpec(null, null, null, 120, 60, 6)

    assertEquals(4, run.copy(sets = 4).runRepeats(timer))
    assertEquals(6, run.runRepeats(timer))
    assertEquals(1, run.runRepeats(timer.copy(rounds = null)))
    assertEquals(1, run.runRepeats(timer.copy(rounds = 0)))
  }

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

  @Test
  fun `parseRunClock reads minutes and seconds below an hour`() {
    assertEquals(0, parseRunClock("0:00"))
    assertEquals(307, parseRunClock("5:07"))
    assertEquals(3_599, parseRunClock("59:59"))
  }

  @Test
  fun `parseRunClock reads hours from one hour on`() {
    assertEquals(3_600, parseRunClock("1:00:00"))
    assertEquals(45_296, parseRunClock("12:34:56"))
  }

  @Test
  fun `parseRunClock trims surrounding spaces`() {
    assertEquals(1_660, parseRunClock(" 27:40 "))
  }

  @Test
  fun `parseRunClock rejects text that is not a clock`() {
    for (text in listOf("", "27", "27:60", "1:60:00", "1:00:60", "abc", "1:2:3")) {
      assertNull(parseRunClock(text), "expected null for \"$text\"")
    }
  }

  @Test
  fun `parseRunClock and formatRunClock round trip`() {
    for (seconds in listOf(0, 59, 60, 307, 3_599, 3_600, 3_725, 45_296)) {
      assertEquals(seconds, parseRunClock(formatRunClock(seconds)), "round trip of $seconds")
    }
  }

  @Test
  fun `runSessionLog skips a log with zero distance and time`() {
    val record = record(plan = runPlan(), logs = listOf(log(0.0, 0), log(120.0, 30)))

    assertEquals(120.0, record.runSessionLog()?.distanceM)
    assertEquals(30, record.runSessionLog()?.timeSec)
  }

  @Test
  fun `runSessionLog keeps a log with only a positive distance`() {
    val record = record(plan = runPlan(), logs = listOf(log(250.0, null)))

    assertEquals(250.0, record.runSessionLog()?.distanceM)
    assertNull(record.runSessionLog()?.timeSec)
  }

  @Test
  fun `runSessionLog keeps a log with only a positive time`() {
    val record = record(plan = runPlan(), logs = listOf(log(null, 75)))

    assertEquals(75, record.runSessionLog()?.timeSec)
    assertNull(record.runSessionLog()?.distanceM)
  }

  @Test
  fun `a caption ignores a zero distance but keeps a one second time`() {
    val record = record(plan = runPlan(), logs = listOf(log(0.0, 1)))

    assertEquals("Run 0:01", record.runSessionCaption())
  }

  @Test
  fun `a caption keeps a one meter distance without time`() {
    val record = record(plan = runPlan(), logs = listOf(log(1.0, 0)))

    assertEquals("Run 0.001 km", record.runSessionCaption())
  }

  @Test
  fun `a caption with distance and time reads kilometers and the clock`() {
    val record = record(plan = runPlan(), logs = listOf(log(5_200.0, 1_660)))

    assertEquals("Run 5.2 km, 27:40", record.runSessionCaption())
  }

  @Test
  fun `run equipment maps each run id and nothing else`() {
    assertEquals(Equipment.RunningRoute, runSessionEquipment("outdoor_run"))
    assertEquals(Equipment.Treadmill, runSessionEquipment("treadmill_run"))
    assertEquals(Equipment.Treadmill, runSessionEquipment("Running_Treadmill"))
    assertNull(runSessionEquipment("barbell_back_squat"))
  }

  private fun log(distanceM: Double?, timeSec: Int?) =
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
