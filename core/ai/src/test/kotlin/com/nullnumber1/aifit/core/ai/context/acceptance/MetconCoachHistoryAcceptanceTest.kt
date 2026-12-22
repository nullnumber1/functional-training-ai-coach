package com.nullnumber1.aifit.core.ai.context.acceptance

import com.nullnumber1.aifit.core.ai.context.HistorySummaryRenderer
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.summary.HistorySummary
import com.nullnumber1.aifit.core.model.history.summary.MetconEntry
import com.nullnumber1.aifit.core.model.history.summary.MetconHistory
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Acceptance tests of #710 for the history sent to the coach: a metcon result is described by the
 * format of its block, and an AMRAP line keeps its current meaning.
 */
class MetconCoachHistoryAcceptanceTest {

  @Test
  fun `a repeated for time block reports its times instead of zero rounds`() {
    val line =
      line(
        BlockFormat.ForTime,
        MetconResult(0, rounds = 0, extraReps = null, timeSec = 300, cappedOut = false),
        MetconResult(0, rounds = 0, extraReps = null, timeSec = 280, cappedOut = false),
      )

    assertEquals("metcon|squatx5: 2026-11-20 300; 2026-11-21 280", line)
  }

  @Test
  fun `an amrap line keeps zero rounds and its extra reps`() {
    val line =
      line(
        BlockFormat.Amrap,
        MetconResult(0, rounds = 0, extraReps = null, timeSec = 300, cappedOut = false),
        MetconResult(0, rounds = 5, extraReps = 3, timeSec = 300, cappedOut = false),
      )

    assertEquals("metcon|squatx5: 2026-11-20 0; 2026-11-21 5+3", line)
  }

  @Test
  fun `a capped for time block stays capped`() {
    val line =
      line(
        BlockFormat.ForTime,
        MetconResult(0, rounds = 4, extraReps = null, timeSec = 300, cappedOut = true),
        MetconResult(0, rounds = 0, extraReps = null, timeSec = 600, cappedOut = true),
      )

    assertEquals("metcon|squatx5: 2026-11-20 capped; 2026-11-21 capped", line)
  }

  @Test
  fun `a for time block with rounds and a time reports the time`() {
    val line =
      line(
        BlockFormat.ForTime,
        MetconResult(0, rounds = 3, extraReps = null, timeSec = 754, cappedOut = false),
      )

    assertEquals("metcon|squatx5: 2026-11-20 754", line)
  }

  @Test
  fun `a for time block without a time reports its rounds and extra reps`() {
    val line =
      line(
        BlockFormat.ForTime,
        MetconResult(0, rounds = 2, extraReps = 5, timeSec = null, cappedOut = false),
      )

    assertEquals("metcon|squatx5: 2026-11-20 2+5", line)
  }

  @Test
  fun `a for time block without values has an empty result`() {
    val line =
      line(
        BlockFormat.ForTime,
        MetconResult(0, rounds = 0, extraReps = null, timeSec = null, cappedOut = false),
      )

    assertEquals("metcon|squatx5: 2026-11-20 -", line)
  }

  private fun line(format: BlockFormat, vararg results: MetconResult): String {
    val start = LocalDate.of(2026, 11, 20)
    val history =
      MetconHistory(
        key = "metcon|squatx5",
        format = format,
        exerciseIds = listOf("squat"),
        entries =
          results.mapIndexed { index, result ->
            MetconEntry(start.plusDays(index.toLong()), "w$index", result)
          },
      )
    val summary =
      HistorySummary(
        completedCount = results.size,
        daysSinceLastWorkout = null,
        exercises = emptyList(),
        patterns = emptyList(),
        attendance = emptyList(),
        metcons = listOf(history),
      )
    return HistorySummaryRenderer.render(summary).lines().last()
  }
}
