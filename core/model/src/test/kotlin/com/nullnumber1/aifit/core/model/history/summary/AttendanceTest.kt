package com.nullnumber1.aifit.core.model.history.summary

import com.nullnumber1.aifit.core.model.DEFAULT_PLACE_ID
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class AttendanceTest {
  private val utc = ZoneId.of("UTC")

  @Test
  fun `empty history yields exactly weeks zero counts ending with the current week`() {
    val today = LocalDate.parse("2026-12-03")

    val result = attendance(emptyList(), utc, today, weeks = 4)

    assertEquals(4, result.size)
    assertEquals(
      (0 until 4).map { WeeklyAttendance(LocalDate.parse("2026-11-09").plusWeeks(it.toLong()), 0) },
      result,
    )
  }

  @Test
  fun `Sunday and Monday belong to different weeks and older weeks are outside the window`() {
    val records =
      listOf(
        completedRecord("sun", "2026-12-06T12:00:00Z"),
        completedRecord("tue", "2026-12-01T12:00:00Z"),
        completedRecord("mon", "2026-12-07T12:00:00Z"),
        completedRecord("old", "2026-11-22T12:00:00Z"),
        unfinishedRecord(WorkoutStatus.Generated),
        unfinishedRecord(WorkoutStatus.InProgress),
        unfinishedRecord(WorkoutStatus.Cancelled),
      )

    val result = attendance(records, utc, LocalDate.parse("2026-12-07"), weeks = 3)

    assertEquals(
      listOf(
        WeeklyAttendance(LocalDate.parse("2026-11-23"), 0),
        WeeklyAttendance(LocalDate.parse("2026-11-30"), 2, mapOf(DEFAULT_PLACE_ID to 2)),
        WeeklyAttendance(LocalDate.parse("2026-12-07"), 1, mapOf(DEFAULT_PLACE_ID to 1)),
      ),
      result,
    )
  }

  @Test
  fun `the completion date is converted to the requested zone before grouping`() {
    val records = listOf(completedRecord("late", "2026-12-06T23:30:00Z"))
    val today = LocalDate.parse("2026-12-07")

    assertEquals(
      listOf(
        WeeklyAttendance(LocalDate.parse("2026-11-30"), 1, mapOf(DEFAULT_PLACE_ID to 1)),
        WeeklyAttendance(LocalDate.parse("2026-12-07"), 0),
      ),
      attendance(records, utc, today, weeks = 2),
    )
    assertEquals(
      listOf(
        WeeklyAttendance(LocalDate.parse("2026-11-30"), 0),
        WeeklyAttendance(LocalDate.parse("2026-12-07"), 1, mapOf(DEFAULT_PLACE_ID to 1)),
      ),
      attendance(records, ZoneId.of("Europe/Moscow"), today, weeks = 2),
    )
  }

  @Test
  fun `a single week has one entry and a non positive week count is rejected`() {
    val today = LocalDate.parse("2026-12-07")

    assertEquals(
      listOf(WeeklyAttendance(today, 0)),
      attendance(emptyList(), utc, today, weeks = 1),
    )
    assertFailsWith<IllegalArgumentException> { attendance(emptyList(), utc, today, weeks = 0) }
  }
}
