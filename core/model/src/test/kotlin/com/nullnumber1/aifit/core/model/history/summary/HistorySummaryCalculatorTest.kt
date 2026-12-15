package com.nullnumber1.aifit.core.model.history.summary

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.history.SetLog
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
  fun `pending debriefs are skipped until their facts are written`() {
    val plan = planOf(exerciseItem("squat"))
    val real = completedRecord("w1", "2026-12-06T10:00:00Z", plan, listOf(setLog(kg = 60.0)))
    val pending =
      completedRecord(
          "w2",
          "2026-12-07T10:00:00Z",
          plan,
          listOf(setLog(kg = 999.0)),
        )
        .copy(debriefPending = true)

    val pendingSummary =
      HistorySummaryCalculator.calculate(
        listOf(real, pending),
        mapOf("squat" to MovementPattern.Squat),
        utc,
        today,
      )

    assertEquals(1, pendingSummary.completedCount)
    assertEquals(60.0, pendingSummary.exercises.single().bestTopKg)
    assertEquals(
      listOf(WeeklyAttendance(LocalDate.parse("2026-11-30"), 1, noPlace = 1)),
      pendingSummary.attendance.filter { it.count > 0 },
    )

    val resolved =
      HistorySummaryCalculator.calculate(
        listOf(real, pending.copy(debriefPending = false)),
        mapOf("squat" to MovementPattern.Squat),
        utc,
        today,
      )
    assertEquals(2, resolved.completedCount)
    assertEquals(999.0, resolved.exercises.single().bestTopKg)
  }

  @Test
  fun `a merged id and its kept id share one exercise in the summary`() {
    val records =
      listOf(
        completedRecord(
          "old",
          "2026-12-05T10:00:00Z",
          planOf(exerciseItem("Running_Treadmill")),
          listOf(setLog(kg = 60.0)),
        ),
        completedRecord(
          "current",
          "2026-12-06T10:00:00Z",
          planOf(exerciseItem("treadmill_run")),
          listOf(setLog(kg = 70.0)),
        ),
      )

    val summary =
      HistorySummaryCalculator.calculate(
        records,
        mapOf("treadmill_run" to MovementPattern.Cardio),
        utc,
        today,
      )

    assertEquals(listOf("treadmill_run"), summary.exercises.map { it.exerciseId })
    assertEquals(2, summary.exercises.single().sessions.size)
    assertEquals(
      today.minusDays(1),
      summary.patterns.first { it.pattern == MovementPattern.Cardio }.lastDate,
    )
  }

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
        WeeklyAttendance(LocalDate.parse("2026-11-30"), 1, noPlace = 1),
        WeeklyAttendance(today, 1, noPlace = 1),
      ),
      summary.attendance.filter { it.count > 0 },
    )
    assertEquals(1, summary.metcons.size)
    assertEquals(listOf("w1", "w2"), summary.metcons.single().entries.map { it.workoutId })
  }

  @Test
  fun `attendance splits completed workouts by their stored place id`() {
    fun at(id: String, time: String, place: String?) =
      completedRecord(id, time).copy(placeId = place)

    val summary =
      HistorySummaryCalculator.calculate(
        listOf(
          at("g1", "2026-12-07T10:00:00Z", "gym"),
          at("g2", "2026-12-08T10:00:00Z", "gym"),
          at("o1", "2026-12-09T10:00:00Z", "outdoors"),
          at("none", "2026-12-10T10:00:00Z", null),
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
    assertEquals(mapOf("gym" to 2, "outdoors" to 1), current.byPlace)
    assertEquals(2, current.noPlace)
    assertEquals(mapOf("gym" to "Gym", "outdoors" to "Outdoors"), summary.placeNames)
  }

  @Test
  fun `workouts without a place id count as no place`() {
    val summary =
      HistorySummaryCalculator.calculate(
        listOf(
          completedRecord("legacy-1", "2026-12-07T10:00:00Z"),
          completedRecord("legacy-2", "2026-12-08T10:00:00Z"),
        ),
        emptyMap(),
        utc,
        today,
      )

    val week = summary.attendance.last()
    assertEquals(2, week.count)
    assertEquals(emptyMap<String, Int>(), week.byPlace)
    assertEquals(2, week.noPlace)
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
    assertEquals(12, summary.running.size)
    assertTrue(summary.running.all { it.distanceKm == 0.0 && it.runs.isEmpty() })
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
        WeeklyAttendance(LocalDate.parse("2026-11-30"), 1, noPlace = 1),
        WeeklyAttendance(today, 1, noPlace = 1),
      ),
      summary.attendance.filter { it.count > 0 },
    )
  }

  @Test
  fun `running distance is summed per completion week from completed run sessions`() {
    val runPlan = planOf(exerciseItem("outdoor_run"))
    fun run(id: String, at: String, distanceM: Double, timeSec: Int) =
      completedRecord(
        id,
        at,
        runPlan,
        listOf(SetLog(0, 0, 0, null, null, timeSec, true, distanceM)),
      )
    val mixedPlan =
      planOfBlocks(
        Block(
          BlockKind.Strength,
          BlockFormat.Sets,
          timer(),
          listOf(exerciseItem("outdoor_run")),
          null,
        ),
        Block(BlockKind.Strength, BlockFormat.Sets, timer(), listOf(exerciseItem("squat")), null),
      )

    val summary =
      HistorySummaryCalculator.calculate(
        listOf(
          run("r1", "2026-11-30T10:00:00Z", 8_000.0, 2_400),
          run("r2", "2026-12-07T08:00:00Z", 5_000.0, 1_500),
          run("r3", "2026-12-08T08:00:00Z", 7_400.0, 2_220),
          // A run inside a larger plan is not a run session, whatever its log says.
          completedRecord(
            "mixed",
            "2026-12-09T08:00:00Z",
            mixedPlan,
            listOf(SetLog(0, 0, 0, null, null, 900, true, 9_000.0)),
          ),
          unfinishedRecord(WorkoutStatus.Generated, "later", runPlan),
        ),
        emptyMap(),
        utc,
        today,
      )

    assertEquals(12, summary.running.size)
    assertEquals(today, summary.running.last().weekStart)
    assertEquals(
      listOf(
        WeeklyRunning(
          LocalDate.parse("2026-11-30"),
          8.0,
          listOf(RunEntry(LocalDate.parse("2026-11-30"), 8_000.0, 2_400)),
        ),
        WeeklyRunning(
          today,
          12.4,
          listOf(
            RunEntry(today, 5_000.0, 1_500),
            RunEntry(LocalDate.parse("2026-12-08"), 7_400.0, 2_220),
          ),
        ),
      ),
      summary.running.filter { it.runs.isNotEmpty() },
    )
    assertEquals(300.0, summary.running.first { it.runs.isNotEmpty() }.paceSecPerKm!!, 0.0001)
    assertEquals(300.0, summary.running.last().paceSecPerKm!!, 0.0001)
  }

  @Test
  fun `running weeks use the requested zone and a run without time has no pace`() {
    val runPlan = planOf(exerciseItem("treadmill_run"))
    val noTime = SetLog(0, 0, 0, null, null, null, true, 3_000.0)
    val noDistance = SetLog(0, 0, 0, null, null, 1_200, true)

    val summary =
      HistorySummaryCalculator.calculate(
        listOf(
          completedRecord("timed", "2026-12-06T23:30:00Z", runPlan, listOf(runLog(5_000.0, 1_500))),
          completedRecord("distance", "2026-12-07T09:00:00Z", runPlan, listOf(noTime)),
          completedRecord("clock", "2026-12-07T10:00:00Z", runPlan, listOf(noDistance)),
        ),
        emptyMap(),
        ZoneId.of("Europe/Moscow"),
        today,
      )

    val week = summary.running.last()
    assertEquals(today, week.weekStart)
    assertEquals(8.0, week.distanceKm, 0.0001)
    assertEquals(2, week.runs.size)
    assertEquals(300.0, week.runs[0].paceSecPerKm!!, 0.0001)
    assertNull(week.runs[1].paceSecPerKm)
    // A run without a time contributes distance, but must not dilute the week's pace.
    assertEquals(300.0, week.paceSecPerKm!!, 0.0001)
  }
}

private fun runLog(distanceM: Double, timeSec: Int) =
  SetLog(0, 0, 0, null, null, timeSec, true, distanceM)
