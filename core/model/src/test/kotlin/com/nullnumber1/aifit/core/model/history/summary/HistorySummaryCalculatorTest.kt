package com.nullnumber1.aifit.core.model.history.summary

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.DEFAULT_PLACE_ID
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HistorySummaryCalculatorTest {
  private val utc = ZoneId.of("UTC")
  private val today = LocalDate.parse("2026-12-07")

  @Test
  fun `calculate collects every layer from completed workouts only`() {
    val strength =
      Block(BlockKind.Strength, BlockFormat.Sets, timer(), listOf(exerciseItem("squat")), null)
    val metcon =
      metconBlock(BlockFormat.Amrap, timer(timeCapSec = 300), metconItem("squat", reps = 5))
    val plan = planOfBlocks(strength, metcon)
    val records =
      listOf(
        completedRecord(
          "w1",
          "2026-12-06T10:00:00Z",
          plan,
          listOf(setLog(kg = 60.0)),
          listOf(metconResult(1)),
        ),
        completedRecord(
          "w2",
          "2026-12-07T10:00:00Z",
          plan,
          listOf(setLog(kg = 70.0)),
          listOf(metconResult(1)),
        ),
        unfinishedRecord(
          WorkoutStatus.Generated,
          "w3",
          plan,
          listOf(metconResult(1), metconResult(1)),
        ),
      )

    val summary =
      HistorySummaryCalculator.calculate(
        records,
        mapOf("squat" to MovementPattern.Squat),
        utc,
        today,
      )

    assertEquals(2, summary.completedCount)
    assertEquals(listOf("squat"), summary.exercises.map { it.exerciseId })
    assertEquals(70.0, summary.exercises.single().bestTopKg)
    assertEquals(today, summary.exercises.single().bestTopKgDate)
    assertEquals(today, summary.patterns.first { it.pattern == MovementPattern.Squat }.lastDate)
    assertEquals(0, summary.patterns.first { it.pattern == MovementPattern.Squat }.daysSince)
    assertTrue(
      summary.patterns.filter { it.pattern != MovementPattern.Squat }.all { it.lastDate == null },
    )
    assertEquals(12, summary.attendance.size)
    assertEquals(
      listOf(
        WeeklyAttendance(LocalDate.parse("2026-11-30"), 1, mapOf(DEFAULT_PLACE_ID to 1)),
        WeeklyAttendance(today, 1, mapOf(DEFAULT_PLACE_ID to 1)),
      ),
      summary.attendance.filter { it.count > 0 },
    )
    assertEquals(1, summary.metcons.size)
    assertEquals(listOf("w1", "w2"), summary.metcons.single().entries.map { it.workoutId })
  }

  @Test
  fun `attendance splits completed workouts by their check-in place`() {
    fun at(id: String, time: String, place: String?) =
      completedRecord(id, time).copy(checkin = Checkin(40, 3, emptyList(), null, place))

    val summary =
      HistorySummaryCalculator.calculate(
        listOf(
          at("g1", "2026-12-07T10:00:00Z", "gym"),
          at("g2", "2026-12-08T10:00:00Z", "gym"),
          at("o1", "2026-12-09T10:00:00Z", "outdoors"),
          at("unknown-1", "2026-12-10T10:00:00Z", null),
          at("blank", "2026-12-11T10:00:00Z", ""),
          unfinishedRecord(WorkoutStatus.Generated, "not-completed"),
        ),
        emptyMap(),
        utc,
        today,
        placeNames = mapOf("gym" to "Gym", "outdoors" to "Outdoors"),
      )

    val current = summary.attendance.last()
    assertEquals(today, current.weekStart)
    assertEquals(5, current.count)
    assertEquals(
      mapOf(DEFAULT_PLACE_ID to 4, "outdoors" to 1),
      current.byPlace,
    )
    assertEquals(mapOf("gym" to "Gym", "outdoors" to "Outdoors"), summary.placeNames)
  }

  @Test
  fun `workouts without a place id count under the default place`() {
    val summary =
      HistorySummaryCalculator.calculate(
        listOf(
          completedRecord("legacy-1", "2026-12-07T10:00:00Z"),
          completedRecord("legacy-2", "2026-12-08T10:00:00Z"),
        ),
        emptyMap(),
        utc,
        today,
        placeNames = mapOf(DEFAULT_PLACE_ID to "Gym"),
      )

    val week = summary.attendance.last()
    assertEquals(2, week.count)
    assertEquals(mapOf(DEFAULT_PLACE_ID to 2), week.byPlace)
  }

  @Test
  fun `days since last workout counts whole days from the newest completion`() {
    val summary =
      HistorySummaryCalculator.calculate(
        listOf(completedRecord("w1", "2026-10-23T10:00:00Z")),
        emptyMap(),
        utc,
        today,
      )

    assertEquals(45, summary.daysSinceLastWorkout)
  }

  @Test
  fun `unfinished workouts after the last completion do not count as a workout`() {
    val plan = planOf(exerciseItem("squat"))
    val summary =
      HistorySummaryCalculator.calculate(
        listOf(
          completedRecord("w1", "2026-10-23T10:00:00Z", plan),
          unfinishedRecord(WorkoutStatus.InProgress, "w2", plan),
          unfinishedRecord(WorkoutStatus.Cancelled, "w3", plan),
        ),
        emptyMap(),
        utc,
        today,
      )

    assertEquals(45, summary.daysSinceLastWorkout)
  }

  @Test
  fun `days since last workout is null without a completed workout`() {
    val summary =
      HistorySummaryCalculator.calculate(
        listOf(unfinishedRecord(WorkoutStatus.InProgress)),
        emptyMap(),
        utc,
        today,
      )

    assertNull(summary.daysSinceLastWorkout)
  }

  @Test
  fun `completion after today reports no days since last workout`() {
    val summary =
      HistorySummaryCalculator.calculate(
        listOf(completedRecord("w1", "2026-12-09T10:00:00Z")),
        emptyMap(),
        utc,
        today,
      )

    assertEquals(0, summary.daysSinceLastWorkout)
  }

  @Test
  fun `empty history has empty aggregates and patterns never trained`() {
    val summary = HistorySummaryCalculator.calculate(emptyList(), emptyMap(), utc, today)

    assertEquals(0, summary.completedCount)
    assertEquals(emptyList<ExerciseStats>(), summary.exercises)
    assertEquals(emptyList<MetconHistory>(), summary.metcons)
    assertEquals(12, summary.attendance.size)
    assertTrue(summary.attendance.all { it.count == 0 })
    assertEquals(MovementPattern.entries, summary.patterns.map { it.pattern })
    assertTrue(summary.patterns.all { it.lastDate == null && it.daysSince == null })
  }

  @Test
  fun `all layers use the requested zone`() {
    val plan = planOfBlocks(metconBlock(BlockFormat.Tabata, timer(), metconItem("squat", reps = 5)))
    val records =
      listOf(
        completedRecord(
          "w1",
          "2026-12-05T23:30:00Z",
          plan,
          metconResults = listOf(metconResult(0)),
        ),
        completedRecord(
          "w2",
          "2026-12-06T23:30:00Z",
          plan,
          metconResults = listOf(metconResult(0)),
        ),
      )

    val summary =
      HistorySummaryCalculator.calculate(
        records,
        mapOf("squat" to MovementPattern.Squat),
        ZoneId.of("Europe/Moscow"),
        today,
      )

    val zoneDates = listOf(LocalDate.parse("2026-12-06"), today)
    assertEquals(zoneDates, summary.exercises.single().sessions.map { it.date })
    assertEquals(today, summary.patterns.first { it.pattern == MovementPattern.Squat }.lastDate)
    assertEquals(zoneDates, summary.metcons.single().entries.map { it.date })
    assertEquals(
      listOf(
        WeeklyAttendance(LocalDate.parse("2026-11-30"), 1, mapOf(DEFAULT_PLACE_ID to 1)),
        WeeklyAttendance(today, 1, mapOf(DEFAULT_PLACE_ID to 1)),
      ),
      summary.attendance.filter { it.count > 0 },
    )
  }
}
