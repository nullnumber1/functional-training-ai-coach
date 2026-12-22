package com.nullnumber1.aifit.core.ai.context

import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.summary.ExerciseSession
import com.nullnumber1.aifit.core.model.history.summary.ExerciseStats
import com.nullnumber1.aifit.core.model.history.summary.HistorySummary
import com.nullnumber1.aifit.core.model.history.summary.MetconEntry
import com.nullnumber1.aifit.core.model.history.summary.MetconHistory
import com.nullnumber1.aifit.core.model.history.summary.PatternRecency
import com.nullnumber1.aifit.core.model.history.summary.RepeatedRun
import com.nullnumber1.aifit.core.model.history.summary.RepeatedRunEntry
import com.nullnumber1.aifit.core.model.history.summary.Trend
import com.nullnumber1.aifit.core.model.history.summary.WeeklyAttendance
import com.nullnumber1.aifit.core.model.history.summary.WeeklyRunning
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class HistorySummaryRendererTest {
  @Test
  fun `empty summary has the completed count and no last workout`() {
    assertEquals(
      "Completed workouts: 0\nDays since last workout: never",
      HistorySummaryRenderer.render(emptySummary()),
    )
  }

  @Test
  fun `days since last workout is the second line with the number`() {
    val lines = HistorySummaryRenderer.render(summaryWithAllLayers()).lines()

    assertEquals("Completed workouts: 3", lines[0])
    assertEquals("Days since last workout: 45", lines[1])
  }

  @Test
  fun `days since last workout renders never when nothing was completed`() {
    val lines = HistorySummaryRenderer.render(emptySummary()).lines()

    assertEquals("Completed workouts: 0", lines[0])
    assertEquals("Days since last workout: never", lines[1])
  }

  @Test
  fun `all layer two aggregates are rendered as compact lines`() {
    val expected =
      listOf(
          "Completed workouts: 3",
          "Days since last workout: 45",
          "squat: last 2026-12-01 top 60 vol 900 reps 15; best 65 on 2026-11-20; trend up",
          "hinge: last 2026-11-28 top - vol 0 reps 0; best - on -; trend -",
          "squat: 5 days ago",
          "hinge: never",
          "2026-11-30: 2",
          "for_time|squatx5: 2026-12-01 5+3; 2026-11-20 420; 2026-11-10 capped",
        )
        .joinToString("\n")

    assertEquals(expected, HistorySummaryRenderer.render(summaryWithAllLayers()))
  }

  @Test
  fun `bodyweight hold and run facts extend the per exercise line`() {
    val date = LocalDate.of(2026, 12, 1)
    val summary =
      emptySummary()
        .copy(
          exercises =
            listOf(
              ExerciseStats(
                "pull_up",
                listOf(ExerciseSession(date, "w1", null, 0.0, 25, maxBodyweightReps = 10)),
                null,
                null,
                null,
                bestBodyweightReps = 10,
                bestBodyweightRepsDate = date,
              ),
              ExerciseStats(
                "plank",
                listOf(ExerciseSession(date, "w2", null, 0.0, 0, maxHoldSec = 60)),
                null,
                null,
                null,
              ),
              ExerciseStats(
                "run_outdoor",
                listOf(
                  ExerciseSession(date, "w3", null, 0.0, 0, distanceM = 3000.0, runTimeSec = 990),
                ),
                null,
                null,
                null,
              ),
            ),
        )

    assertEquals(
      listOf(
        "Completed workouts: 0",
        "Days since last workout: never",
        "pull_up: last 2026-12-01 top - vol 0 reps 25 bodyweight max 10 reps; " +
          "best - on -; best bodyweight 10 reps on 2026-12-01; trend -",
        "plank: last 2026-12-01 top - vol 0 reps 0 hold 1 min; best - on -; trend -",
        "run_outdoor: last 2026-12-01 top - vol 0 reps 0 distance 3000 m in 16 min 30 s; " +
          "best - on -; trend -",
      ),
      HistorySummaryRenderer.render(summary).lines(),
    )
  }

  @Test
  fun `attendance by place is rendered for the last four weeks only`() {
    val weeks =
      listOf(
        WeeklyAttendance(LocalDate.of(2026, 11, 9), 3, mapOf("gym" to 2, "outdoors" to 1)),
        WeeklyAttendance(LocalDate.of(2026, 11, 16), 1, mapOf("gym" to 1)),
        WeeklyAttendance(LocalDate.of(2026, 11, 23), 0),
        WeeklyAttendance(LocalDate.of(2026, 11, 30), 4, mapOf("outdoors" to 3, "gym" to 1)),
        WeeklyAttendance(LocalDate.of(2026, 12, 7), 1, mapOf("gym" to 1)),
      )
    val summary =
      emptySummary()
        .copy(
          attendance = weeks,
          placeNames = mapOf("gym" to "Gym", "outdoors" to "Outdoors"),
        )

    assertEquals(
      listOf(
        "Completed workouts: 0",
        "Days since last workout: never",
        "2026-11-09: 3",
        "2026-11-16: 1",
        "2026-11-23: 0",
        "2026-11-30: 4",
        "2026-12-07: 1",
        "Attendance by place:",
        "2026-11-16: Gym 1",
        "2026-11-23: none",
        "2026-11-30: Outdoors 3, Gym 1",
        "2026-12-07: Gym 1",
      ),
      HistorySummaryRenderer.render(summary).lines(),
    )
  }

  @Test
  fun `attendance by place renders display names instead of ids`() {
    val weeks =
      listOf(
        WeeklyAttendance(
          LocalDate.of(2026, 12, 7),
          3,
          mapOf("gym" to 2, "park-1" to 1),
        ),
      )
    val summary =
      emptySummary()
        .copy(
          attendance = weeks,
          placeNames = mapOf("gym" to "Gym", "park-1" to "Outdoor park"),
        )

    val lines = HistorySummaryRenderer.render(summary).lines()

    assertEquals("Attendance by place:", lines[3])
    assertEquals("2026-12-07: Gym 2, Outdoor park 1", lines[4])
  }

  @Test
  fun `unknown ids and workouts without a place are reported as no place`() {
    val summary =
      emptySummary()
        .copy(
          attendance =
            listOf(
              WeeklyAttendance(
                LocalDate.of(2026, 12, 7),
                4,
                mapOf("gym" to 2, "outdoors" to 1, "ghost" to 1),
              ),
            ),
          placeNames = mapOf("gym" to "Gym", "outdoors" to "Outdoors"),
        )

    val lines = HistorySummaryRenderer.render(summary).lines()

    assertEquals("Attendance by place:", lines[3])
    assertEquals("2026-12-07: Gym 2, Outdoors 1, no place 1", lines[4])
  }

  @Test
  fun `one place plus no place still renders the block`() {
    val summary =
      emptySummary()
        .copy(
          attendance =
            listOf(WeeklyAttendance(LocalDate.of(2026, 12, 7), 3, mapOf("gym" to 2), noPlace = 1)),
          placeNames = mapOf("gym" to "Gym"),
        )

    val lines = HistorySummaryRenderer.render(summary).lines()

    assertEquals("Attendance by place:", lines[3])
    assertEquals("2026-12-07: Gym 2, no place 1", lines[4])
  }

  @Test
  fun `running distance renders this week and last week with one decimal`() {
    val summary =
      emptySummary()
        .copy(
          running =
            listOf(
              WeeklyRunning(LocalDate.of(2026, 11, 23), 21.26, emptyList()),
              WeeklyRunning(LocalDate.of(2026, 11, 30), 8.0, emptyList()),
              WeeklyRunning(LocalDate.of(2026, 12, 7), 12.4, emptyList()),
            ),
        )

    val lines = HistorySummaryRenderer.render(summary).lines()

    assertEquals("Running: 12.4 km this week, 8.0 km last week", lines.last())
    assertFalse(HistorySummaryRenderer.render(summary).contains("21.26"))
    assertFalse(HistorySummaryRenderer.render(emptySummary()).contains("Running:"))
  }

  @Test
  fun `repeated runs render the latest and best time in unit words`() {
    val summary =
      emptySummary()
        .copy(
          placeNames = mapOf("place-42" to "Riverside Park"),
          repeatedRuns =
            listOf(
              RepeatedRun(
                placeId = "place-42",
                roundedDistanceKm = 5.0,
                entries =
                  listOf(
                    RepeatedRunEntry(
                      LocalDate.of(2026, 11, 20),
                      Instant.parse("2026-11-20T10:00:00Z"),
                      "r1",
                      1_570,
                    ),
                    RepeatedRunEntry(
                      LocalDate.of(2026, 12, 1),
                      Instant.parse("2026-12-01T10:00:00Z"),
                      "r2",
                      1_660,
                    ),
                  ),
              ),
            ),
        )

    val rendered = HistorySummaryRenderer.render(summary)

    assertEquals(
      "Repeated run Riverside Park 5 km: latest 27 min 40 s, best 26 min 10 s",
      rendered.lines().last(),
    )
    assertFalse(rendered.contains("place-42"))
  }

  @Test
  fun `the block is omitted when the whole window has at most one bucket`() {
    fun render(week: WeeklyAttendance, names: Map<String, String>) =
      HistorySummaryRenderer.render(
        emptySummary().copy(attendance = listOf(week), placeNames = names),
      )

    val date = LocalDate.of(2026, 12, 7)
    for (text in listOf("Attendance by place:", "no place", "Gym")) {
      assertFalse(
        render(WeeklyAttendance(date, 2, mapOf("gym" to 2)), mapOf("gym" to "Gym")).contains(text),
      )
      assertFalse(render(WeeklyAttendance(date, 2, noPlace = 2), emptyMap()).contains(text))
      assertFalse(render(WeeklyAttendance(date, 2, mapOf("ghost" to 2)), emptyMap()).contains(text))
      assertFalse(render(WeeklyAttendance(date, 0), emptyMap()).contains(text))
    }
  }

  @Test
  fun `a finished for time result reports its time instead of rounds`() {
    assertEquals(
      "2026-12-01 14; 2026-12-02 754",
      metconLine(
        BlockFormat.ForTime,
        MetconResult(0, 0, null, 14, false),
        MetconResult(0, 3, null, 754, false),
      ),
    )
  }

  @Test
  fun `a capped for time result stays capped`() {
    assertEquals(
      "2026-12-01 capped; 2026-12-02 capped",
      metconLine(
        BlockFormat.ForTime,
        MetconResult(0, 0, null, 600, true),
        MetconResult(0, 4, null, 300, true),
      ),
    )
  }

  @Test
  fun `a for time result without a time reports rounds and extra reps`() {
    assertEquals(
      "2026-12-01 2+5; 2026-12-02 -",
      metconLine(
        BlockFormat.ForTime,
        MetconResult(0, 2, 5, null, false),
        MetconResult(0, 0, null, null, false),
      ),
    )
  }

  @Test
  fun `other metcon formats keep their rounds and extra reps instead of the time`() {
    val result = MetconResult(0, 0, 3, 300, false)
    for (format in
      listOf(
        BlockFormat.Amrap,
        BlockFormat.Emom,
        BlockFormat.Intervals,
        BlockFormat.Tabata,
      )) {
      assertEquals("2026-12-01 0+3", metconLine(format, result), "$format")
    }
  }

  private fun metconLine(format: BlockFormat, vararg results: MetconResult): String {
    val start = LocalDate.of(2026, 12, 1)
    val summary =
      emptySummary()
        .copy(
          metcons =
            listOf(
              MetconHistory(
                "metcon|squatx5",
                format,
                listOf("squat"),
                results.mapIndexed { index, result ->
                  MetconEntry(start.plusDays(index.toLong()), "w$index", result)
                },
              ),
            ),
        )
    val line = HistorySummaryRenderer.render(summary).lines().last()
    val key = "metcon|squatx5: "
    assertTrue(line.startsWith(key), line)
    return line.removePrefix(key)
  }
}

private fun summaryWithAllLayers(): HistorySummary =
  HistorySummary(
    completedCount = 3,
    daysSinceLastWorkout = 45,
    exercises =
      listOf(
        ExerciseStats(
          "squat",
          listOf(ExerciseSession(LocalDate.of(2026, 12, 1), "w1", 60.0, 900.0, 15)),
          65.0,
          LocalDate.of(2026, 11, 20),
          Trend.Up,
        ),
        ExerciseStats(
          "hinge",
          listOf(ExerciseSession(LocalDate.of(2026, 11, 28), "w2", null, 0.0, 0)),
          null,
          null,
          null,
        ),
      ),
    patterns =
      listOf(
        PatternRecency(MovementPattern.Squat, LocalDate.of(2026, 12, 1), 5),
        PatternRecency(MovementPattern.Hinge, null, null),
      ),
    attendance = listOf(WeeklyAttendance(LocalDate.of(2026, 11, 30), 2, mapOf("gym" to 2))),
    metcons =
      listOf(
        MetconHistory(
          "for_time|squatx5",
          BlockFormat.ForTime,
          listOf("squat"),
          listOf(
            MetconEntry(LocalDate.of(2026, 12, 1), "w1", MetconResult(0, 5, 3, null, false)),
            MetconEntry(LocalDate.of(2026, 11, 20), "w2", MetconResult(0, null, null, 420, false)),
            MetconEntry(LocalDate.of(2026, 11, 10), "w3", MetconResult(0, null, null, null, true)),
          ),
        ),
      ),
  )
