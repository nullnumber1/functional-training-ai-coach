package com.nullnumber1.aifit.core.model.history.summary

import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** Boundaries of running history: zero distance, zero time and the pace of a week. */
class RunningHistoryTest {
  private val utc = ZoneId.of("UTC")
  private val date = LocalDate.parse("2026-12-07")

  @Test
  fun `a run entry rejects distance zero and accepts one meter`() {
    assertFailsWith<IllegalArgumentException> { RunEntry(date, -1.0, 60) }
    assertFailsWith<IllegalArgumentException> { RunEntry(date, 0.0, 60) }

    assertEquals(1.0, RunEntry(date, 1.0, 60).distanceM)
  }

  @Test
  fun `pace is null without a positive time and hand computed from one second`() {
    assertNull(RunEntry(date, 500.0, null).paceSecPerKm)
    assertNull(RunEntry(date, 500.0, -1).paceSecPerKm)
    assertNull(RunEntry(date, 500.0, 0).paceSecPerKm)

    // 500 m is 0.5 km, so 100 s over it is 200 s/km.
    assertEquals(200.0, RunEntry(date, 500.0, 100).paceSecPerKm!!, 0.0001)
    // 1 m is 0.001 km, so 1 s over it is 1000 s/km.
    assertEquals(1_000.0, RunEntry(date, 1.0, 1).paceSecPerKm!!, 0.0001)
  }

  @Test
  fun `a week without a timed run has no pace`() {
    assertNull(WeeklyRunning(date, 0.0, emptyList()).paceSecPerKm)
    assertNull(WeeklyRunning(date, 2.0, listOf(RunEntry(date, 2_000.0, null))).paceSecPerKm)
    assertNull(WeeklyRunning(date, 0.5, listOf(RunEntry(date, 500.0, 0))).paceSecPerKm)
  }

  @Test
  fun `weekly pace from one meter and one second is hand computed`() {
    val week = WeeklyRunning(date, 0.001, listOf(RunEntry(date, 1.0, 1)))

    // 1 m is 0.001 km, so 1 s over it is 1000 s/km.
    assertEquals(1_000.0, week.paceSecPerKm!!, 0.0001)
  }

  @Test
  fun `running by week skips a zero distance log and counts one meter`() {
    val weekStart = LocalDate.parse("2026-12-07")
    val records =
      listOf(
        run("zero", "2026-12-07T10:00:00Z", distanceM = 0.0, timeSec = 30),
        run("one", "2026-12-08T10:00:00Z", distanceM = 1.0, timeSec = 1),
      )

    val week = runningByWeek(records, utc, listOf(weekStart)).single()

    assertEquals(weekStart, week.weekStart)
    assertEquals(0.001, week.distanceKm, 0.0001)
    assertEquals(listOf(RunEntry(LocalDate.parse("2026-12-08"), 1.0, 1)), week.runs)
  }

  private fun run(id: String, at: String, distanceM: Double, timeSec: Int) =
    completedRecord(
      id = id,
      at = at,
      plan = planOf(exerciseItem("outdoor_run")),
      logs = listOf(setLog(timeSec = timeSec, distanceM = distanceM)),
    )
}
