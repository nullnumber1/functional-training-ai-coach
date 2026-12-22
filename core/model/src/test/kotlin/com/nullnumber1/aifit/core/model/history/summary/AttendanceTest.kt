package com.nullnumber1.aifit.core.model.history.summary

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
        WeeklyAttendance(LocalDate.parse("2026-11-30"), 2, noPlace = 2),
        WeeklyAttendance(LocalDate.parse("2026-12-07"), 1, noPlace = 1),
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
        WeeklyAttendance(LocalDate.parse("2026-11-30"), 1, noPlace = 1),
        WeeklyAttendance(LocalDate.parse("2026-12-07"), 0),
      ),
      attendance(records, utc, today, weeks = 2),
    )
    assertEquals(
      listOf(
        WeeklyAttendance(LocalDate.parse("2026-11-30"), 0),
        WeeklyAttendance(LocalDate.parse("2026-12-07"), 1, noPlace = 1),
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

  @Test
  fun `attendance splits by place id and counts missing places as no place`() {
    val records =
      listOf(
        completedRecord("g1", "2026-12-07T10:00:00Z").copy(placeId = "gym"),
        completedRecord("g2", "2026-12-08T10:00:00Z").copy(placeId = "gym"),
        completedRecord("o1", "2026-12-09T10:00:00Z").copy(placeId = "outdoors"),
        completedRecord("blank", "2026-12-10T10:00:00Z").copy(placeId = "  "),
        completedRecord("none", "2026-12-11T10:00:00Z"),
      )

    val week = attendance(records, utc, LocalDate.parse("2026-12-07"), weeks = 1).single()

    assertEquals(5, week.count)
    assertEquals(mapOf("gym" to 2, "outdoors" to 1), week.byPlace)
    assertEquals(2, week.noPlace)
  }

  @Test
  fun `place buckets fold unknown ids into no place and sort named buckets by display name`() {
    val week =
      WeeklyAttendance(
        LocalDate.parse("2026-12-07"),
        7,
        mapOf("gym" to 2, "outdoors" to 1, "ghost" to 3),
        noPlace = 1,
      )

    assertEquals(
      listOf(
        AttendanceBucket("gym", 2),
        AttendanceBucket("outdoors", 1),
        AttendanceBucket(null, 4),
      ),
      week.placeBuckets(mapOf("gym" to "Gym", "outdoors" to "Outdoors")),
    )
  }

  @Test
  fun `place buckets keep a known place and fold an unknown place id into no place`() {
    val records =
      listOf(
        completedRecord("known", "2026-12-07T10:00:00Z").copy(placeId = "gym"),
        completedRecord("unknown", "2026-12-08T10:00:00Z").copy(placeId = "ghost"),
        completedRecord("none", "2026-12-09T10:00:00Z"),
      )

    val week = attendance(records, utc, LocalDate.parse("2026-12-07"), weeks = 1).single()

    assertEquals(
      listOf(AttendanceBucket("gym", 1), AttendanceBucket(null, 2)),
      week.placeBuckets(mapOf("gym" to "Gym")),
    )
  }

  @Test
  fun `a no place bucket appears only when its count is positive`() {
    val week = WeeklyAttendance(LocalDate.parse("2026-12-07"), 1, mapOf("gym" to 1), noPlace = 0)

    assertEquals(
      listOf(AttendanceBucket("gym", 1)),
      week.placeBuckets(mapOf("gym" to "Gym")),
    )
    assertEquals(
      listOf(AttendanceBucket("gym", 1), AttendanceBucket(null, 1)),
      week.copy(noPlace = 1).placeBuckets(mapOf("gym" to "Gym")),
    )
  }
}
