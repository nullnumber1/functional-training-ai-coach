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
import com.nullnumber1.aifit.core.model.history.summary.Trend
import com.nullnumber1.aifit.core.model.history.summary.WeeklyAttendance
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class HistorySummaryRendererTest {
  @Test
  fun `empty summary has only the completed count`() {
    assertEquals("Completed workouts: 0", HistorySummaryRenderer.render(emptySummary()))
  }

  @Test
  fun `all layer two aggregates are rendered as compact lines`() {
    val expected =
      listOf(
          "Completed workouts: 3",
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
}

private fun summaryWithAllLayers(): HistorySummary =
  HistorySummary(
    completedCount = 3,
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
    attendance = listOf(WeeklyAttendance(LocalDate.of(2026, 11, 30), 2)),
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
