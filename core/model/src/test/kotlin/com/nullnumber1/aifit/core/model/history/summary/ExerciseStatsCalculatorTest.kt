package com.nullnumber1.aifit.core.model.history.summary

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ExerciseStatsCalculatorTest {
  private val utc = ZoneId.of("UTC")
  private val today = LocalDate.parse("2026-12-04")

  @Test
  fun `unfinished workouts are excluded from stats and patterns`() {
    val records =
      WorkoutStatus.entries
        .filter { it != WorkoutStatus.Completed }
        .map { unfinishedRecord(it, it.name) }

    assertEquals(emptyList<ExerciseStats>(), ExerciseStatsCalculator.exercises(records, utc))
    assertEquals(
      MovementPattern.entries.map { PatternRecency(it, null, null) },
      ExerciseStatsCalculator.patterns(
        records,
        mapOf("squat" to MovementPattern.Squat),
        utc,
        today,
      ),
    )
  }

  @Test
  fun `top kg volume and reps use only qualifying done sets`() {
    val logs =
      listOf(
        setLog(setIndex = 0, kg = 60.0, reps = 5),
        setLog(setIndex = 1, kg = 70.0, reps = 3),
        setLog(setIndex = 2, kg = 999.0, reps = 99, done = false),
        setLog(setIndex = 3, kg = 90.0, reps = 0),
        setLog(setIndex = 4, kg = null, reps = 10),
        setLog(setIndex = 5, kg = 100.0, reps = null),
      )
    val record = completedRecord("w1", "2026-12-01T10:00:00Z", logs = logs)

    val stats = ExerciseStatsCalculator.exercises(listOf(record), utc)

    val session = stats.single().last
    assertEquals(70.0, session.topKg)
    assertEquals(60.0 * 5 + 70.0 * 3, session.volumeKg)
    assertEquals(18, session.totalReps)
  }

  @Test
  fun `max bodyweight reps is the best unweighted rep count`() {
    val logs =
      listOf(
        setLog(setIndex = 0, kg = 60.0, reps = 20), // weighted does not count
        setLog(setIndex = 1, kg = null, reps = 8),
        setLog(setIndex = 2, kg = null, reps = 10),
        setLog(setIndex = 3, kg = null, reps = 0), // zero reps does not count
        setLog(setIndex = 4, kg = null, reps = 15, distanceM = 500.0), // distance does not count
        setLog(setIndex = 5, kg = null, reps = 99, done = false), // not done
      )
    val record = completedRecord("w1", "2026-12-01T10:00:00Z", logs = logs)

    assertEquals(
      10,
      ExerciseStatsCalculator.exercises(listOf(record), utc).single().last.maxBodyweightReps,
    )
  }

  @Test
  fun `max hold sec is the longest timed hold`() {
    val logs =
      listOf(
        setLog(setIndex = 0, kg = null, reps = null, timeSec = 30),
        setLog(setIndex = 1, kg = null, reps = null, timeSec = 60),
        setLog(setIndex = 2, kg = null, reps = null, timeSec = 90, distanceM = 1000.0), // run
        setLog(setIndex = 3, kg = null, reps = null, timeSec = 0), // zero does not count
        setLog(setIndex = 4, kg = null, reps = null, timeSec = 600, done = false), // not done
      )
    val record = completedRecord("w1", "2026-12-01T10:00:00Z", logs = logs)

    assertEquals(
      60,
      ExerciseStatsCalculator.exercises(listOf(record), utc).single().last.maxHoldSec,
    )
  }

  @Test
  fun `distance m sums logged distance`() {
    val logs =
      listOf(
        setLog(setIndex = 0, kg = null, reps = null, distanceM = 1500.0, timeSec = 400),
        setLog(setIndex = 1, kg = null, reps = null, distanceM = 1500.0, timeSec = 590),
        setLog(setIndex = 2, kg = null, reps = 10), // no distance
        setLog(setIndex = 3, kg = null, reps = null, distanceM = 0.0), // zero does not count
      )
    val record = completedRecord("w1", "2026-12-01T10:00:00Z", logs = logs)

    assertEquals(
      3000.0,
      ExerciseStatsCalculator.exercises(listOf(record), utc).single().last.distanceM,
    )
  }

  @Test
  fun `run time sec sums time spent on logged distance`() {
    val logs =
      listOf(
        setLog(setIndex = 0, kg = null, reps = null, distanceM = 1000.0, timeSec = 570),
        setLog(setIndex = 1, kg = null, reps = null, distanceM = 2000.0, timeSec = 420),
        setLog(setIndex = 2, kg = null, reps = null, distanceM = 500.0), // distance without time
        setLog(setIndex = 3, kg = null, reps = null, timeSec = 600), // time without distance
      )
    val record = completedRecord("w1", "2026-12-01T10:00:00Z", logs = logs)

    assertEquals(
      990,
      ExerciseStatsCalculator.exercises(listOf(record), utc).single().last.runTimeSec,
    )
  }

  @Test
  fun `a weighted only session leaves all four new fields null`() {
    val record =
      completedRecord(
        "w1",
        "2026-12-01T10:00:00Z",
        logs = listOf(setLog(kg = 60.0, reps = 5)),
      )

    val session = ExerciseStatsCalculator.exercises(listOf(record), utc).single().last
    assertNull(session.maxBodyweightReps)
    assertNull(session.maxHoldSec)
    assertNull(session.distanceM)
    assertNull(session.runTimeSec)
  }

  @Test
  fun `best bodyweight reps keeps the max and the earliest date on a tie`() {
    val earlier =
      completedRecord(
        "earlier",
        "2026-12-01T10:00:00Z",
        logs = listOf(setLog(kg = null, reps = 10)),
      )
    val tiedLater =
      completedRecord("later", "2026-12-02T10:00:00Z", logs = listOf(setLog(kg = null, reps = 10)))

    val tied = ExerciseStatsCalculator.exercises(listOf(earlier, tiedLater), utc).single()
    assertEquals(10, tied.bestBodyweightReps)
    assertEquals(LocalDate.parse("2026-12-01"), tied.bestBodyweightRepsDate)

    val higherLater =
      completedRecord("later", "2026-12-02T10:00:00Z", logs = listOf(setLog(kg = null, reps = 12)))
    val higher = ExerciseStatsCalculator.exercises(listOf(earlier, higherLater), utc).single()
    assertEquals(12, higher.bestBodyweightReps)
    assertEquals(LocalDate.parse("2026-12-02"), higher.bestBodyweightRepsDate)

    val weighted =
      completedRecord(
        "weighted",
        "2026-12-03T10:00:00Z",
        logs = listOf(setLog(kg = 50.0, reps = 5)),
      )
    val none = ExerciseStatsCalculator.exercises(listOf(weighted), utc).single()
    assertNull(none.bestBodyweightReps)
    assertNull(none.bestBodyweightRepsDate)
  }

  @Test
  fun `set logs with indices outside the plan are ignored`() {
    val logs =
      listOf(
        setLog(blockIndex = 5, itemIndex = 0, kg = 999.0),
        setLog(itemIndex = 7, kg = 999.0),
        setLog(kg = 40.0, reps = 4),
      )
    val record = completedRecord("w1", "2026-12-01T10:00:00Z", logs = logs)

    val session = ExerciseStatsCalculator.exercises(listOf(record), utc).single().last

    assertEquals(40.0, session.topKg)
    assertEquals(160.0, session.volumeKg)
    assertEquals(4, session.totalReps)
  }

  @Test
  fun `an exercise in two positions makes one session`() {
    val plan = planOf(exerciseItem("squat"), exerciseItem("squat"))
    val logs =
      listOf(setLog(itemIndex = 0, kg = 60.0, reps = 5), setLog(itemIndex = 1, kg = 80.0, reps = 3))
    val record = completedRecord("w1", "2026-12-01T10:00:00Z", plan, logs)

    val stats = ExerciseStatsCalculator.exercises(listOf(record), utc)

    assertEquals(1, stats.size)
    assertEquals(1, stats.single().sessions.size)
    assertEquals(80.0, stats.single().last.topKg)
    assertEquals(60.0 * 5 + 80.0 * 3, stats.single().last.volumeKg)
    assertEquals(8, stats.single().last.totalReps)
  }

  @Test
  fun `sessions and exercises are sorted and the best result keeps its date`() {
    val records =
      listOf(
        completedRecord("bench", "2026-12-04T10:00:00Z", planOf(exerciseItem("bench"))),
        completedRecord("deadlift", "2026-12-03T10:00:00Z", planOf(exerciseItem("deadlift"))),
        completedRecord("squat-3", "2026-12-03T10:00:00Z", logs = listOf(setLog(kg = 50.0))),
        completedRecord("squat-1", "2026-12-01T10:00:00Z", logs = listOf(setLog(kg = 90.0))),
        completedRecord("squat-2", "2026-12-02T10:00:00Z", logs = listOf(setLog(kg = 70.0))),
      )

    val stats = ExerciseStatsCalculator.exercises(records, utc)

    assertEquals(listOf("bench", "deadlift", "squat"), stats.map { it.exerciseId })
    val squat = stats.single { it.exerciseId == "squat" }
    assertEquals(
      listOf(
        LocalDate.parse("2026-12-01"),
        LocalDate.parse("2026-12-02"),
        LocalDate.parse("2026-12-03"),
      ),
      squat.sessions.map { it.date },
    )
    assertEquals(90.0, squat.bestTopKg)
    assertEquals(LocalDate.parse("2026-12-01"), squat.bestTopKgDate)
    assertEquals(50.0, squat.last.topKg)
    assertEquals("squat-3", squat.last.workoutId)
  }

  @Test
  fun `trend is null without two weighed sessions`() {
    val oneSession = ExerciseStatsCalculator.exercises(recordsWithTops("w1" to 100.0), utc).single()
    assertNull(oneSession.trend)
    assertEquals(100.0, oneSession.bestTopKg)

    val noWeight = ExerciseStatsCalculator.exercises(recordsWithTops("w1" to null), utc).single()
    assertNull(noWeight.trend)
    assertNull(noWeight.bestTopKg)
    assertNull(noWeight.bestTopKgDate)

    val oneWeighed =
      ExerciseStatsCalculator.exercises(recordsWithTops("w1" to 100.0, "w2" to null), utc).single()
    assertNull(oneWeighed.trend)
    assertNull(oneWeighed.last.topKg)
  }

  @Test
  fun `trend compares the last result with at most three previous sessions`() {
    // The oldest 200 kg is outside the window: using all sessions would give Down instead of Up.
    val records =
      recordsWithTops("w1" to 200.0, "w2" to 10.0, "w3" to 10.0, "w4" to 10.0, "w5" to 11.0)

    assertEquals(Trend.Up, ExerciseStatsCalculator.exercises(records, utc).single().trend)
  }

  @Test
  fun `trend is flat at the threshold boundaries`() {
    val upBoundary = recordsWithTops("w1" to 100.0, "w2" to 100.0, "w3" to 102.5)
    val downBoundary = recordsWithTops("w1" to 100.0, "w2" to 100.0, "w3" to 97.5)

    assertEquals(Trend.Flat, ExerciseStatsCalculator.exercises(upBoundary, utc).single().trend)
    assertEquals(Trend.Flat, ExerciseStatsCalculator.exercises(downBoundary, utc).single().trend)
  }

  @Test
  fun `trend is down when the last result drops`() {
    val records = recordsWithTops("w1" to 100.0, "w2" to 100.0, "w3" to 90.0)

    assertEquals(Trend.Down, ExerciseStatsCalculator.exercises(records, utc).single().trend)
  }

  @Test
  fun `patterns use new exercises and skip ids absent from the catalog`() {
    val plan =
      planOf(
        exerciseItem("squat"),
        newExerciseItem(MovementPattern.Hinge),
        exerciseItem("unknown"),
      )
    val record =
      completedRecord(
        id = "w1",
        at = "2026-12-01T10:00:00Z",
        plan = plan,
        logs =
          listOf(
            setLog(itemIndex = 0, kg = 50.0),
            setLog(itemIndex = 1, kg = 999.0),
            setLog(itemIndex = 2, kg = 999.0),
          ),
      )

    val stats = ExerciseStatsCalculator.exercises(listOf(record), utc)
    assertEquals(listOf("squat", "unknown"), stats.map { it.exerciseId })
    assertEquals(50.0, stats.first { it.exerciseId == "squat" }.last.topKg)

    val recency =
      ExerciseStatsCalculator.patterns(
        listOf(record),
        mapOf("squat" to MovementPattern.Squat),
        utc,
        today,
      )
    assertEquals(MovementPattern.entries, recency.map { it.pattern })
    // The unknown id maps to no pattern; only squat and the new exercise have a date.
    assertEquals(
      listOf(MovementPattern.Squat, MovementPattern.Hinge),
      recency.filter { it.lastDate != null }.map { it.pattern },
    )
    assertEquals(
      LocalDate.parse("2026-12-01"),
      recency.first { it.pattern == MovementPattern.Squat }.lastDate,
    )
    assertEquals(3, recency.first { it.pattern == MovementPattern.Squat }.daysSince)
    assertEquals(
      LocalDate.parse("2026-12-01"),
      recency.first { it.pattern == MovementPattern.Hinge }.lastDate,
    )
    val never = recency.first { it.pattern == MovementPattern.Cardio }
    assertNull(never.lastDate)
    assertNull(never.daysSince)
  }

  @Test
  fun `dates use the requested zone and patterns report days since`() {
    val record = completedRecord("w1", "2026-12-05T23:30:00Z")
    val moscow = ZoneId.of("Europe/Moscow")

    assertEquals(
      LocalDate.parse("2026-12-05"),
      ExerciseStatsCalculator.exercises(listOf(record), utc).single().last.date,
    )
    assertEquals(
      LocalDate.parse("2026-12-06"),
      ExerciseStatsCalculator.exercises(listOf(record), moscow).single().last.date,
    )
    val recency =
      ExerciseStatsCalculator.patterns(
        listOf(record),
        mapOf("squat" to MovementPattern.Squat),
        moscow,
        LocalDate.parse("2026-12-07"),
      )
    assertEquals(1, recency.first { it.pattern == MovementPattern.Squat }.daysSince)
  }

  @Test
  fun `patterns use the latest date regardless of record order`() {
    val recent = completedRecord("recent", "2026-12-04T10:00:00Z")
    val old = completedRecord("old", "2026-12-01T10:00:00Z")
    val patternsById = mapOf("squat" to MovementPattern.Squat)

    listOf(listOf(recent, old), listOf(old, recent)).forEach { records ->
      val squat =
        ExerciseStatsCalculator.patterns(records, patternsById, utc, today).first {
          it.pattern == MovementPattern.Squat
        }

      assertEquals(LocalDate.parse("2026-12-04"), squat.lastDate)
      assertEquals(0, squat.daysSince)
    }
  }

  @Test
  fun `days since is clamped to zero when today precedes the last date`() {
    val record = completedRecord("w1", "2026-12-05T23:30:00Z")

    val squat =
      ExerciseStatsCalculator.patterns(
          listOf(record),
          mapOf("squat" to MovementPattern.Squat),
          utc,
          LocalDate.parse("2026-12-04"),
        )
        .first { it.pattern == MovementPattern.Squat }

    assertEquals(LocalDate.parse("2026-12-05"), squat.lastDate)
    assertEquals(0, squat.daysSince)
  }

  @Test
  fun `sessions on the same day are ordered by completion time not workout id`() {
    // "w-a" finishes later but sorts before "w-z" by id: id ordering would make it first.
    val records =
      listOf(
        completedRecord("w-a", "2026-12-02T20:00:00Z", logs = listOf(setLog(kg = 80.0))),
        completedRecord("w-z", "2026-12-02T08:00:00Z", logs = listOf(setLog(kg = 120.0))),
      )

    listOf(records, records.reversed()).forEach { orderedRecords ->
      val stats = ExerciseStatsCalculator.exercises(orderedRecords, utc).single()

      assertEquals(listOf("w-z", "w-a"), stats.sessions.map { it.workoutId })
      assertEquals("w-a", stats.last.workoutId)
      assertEquals(80.0, stats.last.topKg)
      assertEquals(Trend.Down, stats.trend)
    }
  }

  @Test
  fun `exercises are ordered by the last session date descending`() {
    // Input order follows neither the date nor the id order of the expected result.
    val records =
      listOf(
        completedRecord("a-old", "2026-12-01T10:00:00Z", planOf(exerciseItem("a"))),
        completedRecord("z-new", "2026-12-03T10:00:00Z", planOf(exerciseItem("z"))),
        completedRecord("m-mid", "2026-12-02T10:00:00Z", planOf(exerciseItem("m"))),
      )

    assertEquals(
      listOf("z", "m", "a"),
      ExerciseStatsCalculator.exercises(records, utc).map { it.exerciseId },
    )
  }

  @Test
  fun `exercises on the same date are ordered by id`() {
    val a = completedRecord("a", "2026-12-02T10:00:00Z", planOf(exerciseItem("a")))
    val b = completedRecord("b", "2026-12-02T10:00:00Z", planOf(exerciseItem("b")))

    // Both input orders: a dropped tie breaker keeps the input order in the first case and a
    // reversed tie breaker fails in the second.
    listOf(listOf(b, a), listOf(a, b)).forEach { records ->
      assertEquals(
        listOf("a", "b"),
        ExerciseStatsCalculator.exercises(records, utc).map { it.exerciseId },
      )
    }
  }

  @Test
  fun `sessions with the same completion time are ordered by workout id`() {
    val a = completedRecord("a", "2026-12-02T10:00:00Z", logs = listOf(setLog(kg = 50.0)))
    val b = completedRecord("b", "2026-12-02T10:00:00Z", logs = listOf(setLog(kg = 60.0)))

    listOf(listOf(b, a), listOf(a, b)).forEach { records ->
      assertEquals(
        listOf("a", "b"),
        ExerciseStatsCalculator.exercises(records, utc).single().sessions.map { it.workoutId },
      )
    }
  }

  @Test
  fun `a position in a later block matches its set log`() {
    // The squat sits at block 2, item 1: a position index replaced with 0 would not match the log.
    val plan =
      planOfBlocks(
        Block(BlockKind.Strength, BlockFormat.Sets, timer(), listOf(exerciseItem("row")), null),
        Block(BlockKind.Strength, BlockFormat.Sets, timer(), listOf(exerciseItem("bench")), null),
        Block(
          BlockKind.Strength,
          BlockFormat.Sets,
          timer(),
          listOf(exerciseItem("row"), exerciseItem("squat")),
          null,
        ),
      )
    val record =
      completedRecord(
        "w1",
        "2026-12-01T10:00:00Z",
        plan,
        logs = listOf(setLog(blockIndex = 2, itemIndex = 1, kg = 80.0, reps = 4)),
      )

    val squat =
      ExerciseStatsCalculator.exercises(listOf(record), utc).single { it.exerciseId == "squat" }

    assertEquals(80.0, squat.last.topKg)
    assertEquals(4, squat.last.totalReps)
  }

  @Test
  fun `zero reps hold and run time do not count`() {
    val record =
      completedRecord(
        "w1",
        "2026-12-01T10:00:00Z",
        logs =
          listOf(
            setLog(kg = null, reps = 0),
            setLog(kg = null, reps = null, timeSec = 0),
            setLog(kg = null, reps = null, timeSec = 0, distanceM = 1_000.0),
          ),
      )

    val session = ExerciseStatsCalculator.exercises(listOf(record), utc).single().last

    assertNull(session.maxBodyweightReps)
    assertNull(session.maxHoldSec)
    assertNull(session.runTimeSec)
  }

  @Test
  fun `one rep one second and one run second count`() {
    val record =
      completedRecord(
        "w1",
        "2026-12-01T10:00:00Z",
        logs =
          listOf(
            setLog(kg = null, reps = 1),
            setLog(kg = null, reps = null, timeSec = 1),
            setLog(kg = null, reps = null, timeSec = 1, distanceM = 500.0),
          ),
      )

    val session = ExerciseStatsCalculator.exercises(listOf(record), utc).single().last

    assertEquals(1, session.maxBodyweightReps)
    assertEquals(1, session.maxHoldSec)
    assertEquals(1, session.runTimeSec)
  }

  @Test
  fun `a pattern trained twice on one date keeps that date`() {
    val morning = completedRecord("morning", "2026-12-02T08:00:00Z")
    val evening = completedRecord("evening", "2026-12-02T20:00:00Z")

    val squat =
      ExerciseStatsCalculator.patterns(
          listOf(evening, morning),
          mapOf("squat" to MovementPattern.Squat),
          utc,
          today,
        )
        .first { it.pattern == MovementPattern.Squat }

    assertEquals(LocalDate.parse("2026-12-02"), squat.lastDate)
    assertEquals(2, squat.daysSince)
  }

  @Test
  fun `trend is computed from exactly two sessions`() {
    val records = recordsWithTops("w1" to 100.0, "w2" to 110.0)

    assertEquals(Trend.Up, ExerciseStatsCalculator.exercises(records, utc).single().trend)
  }

  @Test
  fun `trend uses exactly the last four results as its window`() {
    // Baselines: all four [1, 100, 100, 100] average 67 over the first three -> Up; a three-value
    // window [100, 100, 100] averages 100 -> Flat.
    val records = recordsWithTops("w1" to 1.0, "w2" to 100.0, "w3" to 100.0, "w4" to 100.0)

    assertEquals(Trend.Up, ExerciseStatsCalculator.exercises(records, utc).single().trend)
  }

  @Test
  fun `best top kg keeps the earliest date on a tie`() {
    val records = recordsWithTops("w1" to 100.0, "w2" to 100.0)

    val stats = ExerciseStatsCalculator.exercises(records, utc).single()

    assertEquals(100.0, stats.bestTopKg)
    assertEquals(LocalDate.parse("2026-12-01"), stats.bestTopKgDate)
  }

  private fun recordsWithTops(vararg tops: Pair<String, Double?>): List<WorkoutRecord> =
    tops.mapIndexed { index, (id, top) ->
      completedRecord(
        id = id,
        at = "2026-12-${(index + 1).toString().padStart(2, '0')}T10:00:00Z",
        logs = if (top == null) emptyList() else listOf(setLog(kg = top, reps = 5)),
      )
    }
}
