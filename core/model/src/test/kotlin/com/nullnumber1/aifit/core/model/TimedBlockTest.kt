package com.nullnumber1.aifit.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TimedBlockTest {

  private data class Case(val format: BlockFormat, val timer: TimerSpec, val expected: Int?)

  private fun timer(
    durationSec: Int? = null,
    timeCapSec: Int? = null,
    intervalSec: Int? = null,
    workSec: Int? = null,
    restSec: Int? = null,
    rounds: Int? = null,
  ) = TimerSpec(durationSec, timeCapSec, intervalSec, workSec, restSec, rounds)

  @Test
  fun `every format uses its own timer arithmetic`() {
    val cases =
      listOf(
        Case(BlockFormat.Amrap, timer(durationSec = 600), 600),
        Case(BlockFormat.ForTime, timer(timeCapSec = 900), 900),
        Case(BlockFormat.Emom, timer(intervalSec = 60, rounds = 10), 600),
        Case(BlockFormat.Intervals, timer(workSec = 40, restSec = 20, rounds = 5), 280),
        Case(BlockFormat.Tabata, timer(workSec = 20, restSec = 10, rounds = 8), 230),
        Case(BlockFormat.Sets, timer(durationSec = 120), 120),
        Case(BlockFormat.Flow, timer(durationSec = 300), 300),
        Case(BlockFormat.Intervals, timer(workSec = 30, restSec = 600, rounds = 1), 30),
        Case(BlockFormat.Tabata, timer(workSec = 20, restSec = 10, rounds = 1), 20),
      )
    cases.forEach { case ->
      assertEquals(case.expected, timedBlockSeconds(case.format, case.timer), "$case")
    }
  }

  @Test
  fun `a missing field the format needs gives null`() {
    val cases =
      listOf(
        BlockFormat.Amrap to timer(),
        BlockFormat.ForTime to timer(),
        BlockFormat.Emom to timer(rounds = 4),
        BlockFormat.Emom to timer(intervalSec = 60),
        BlockFormat.Intervals to timer(workSec = 30, restSec = 10),
        BlockFormat.Intervals to timer(restSec = 10, rounds = 4),
        BlockFormat.Intervals to timer(workSec = 30, rounds = 4),
        BlockFormat.Tabata to timer(workSec = 30, restSec = 10),
        BlockFormat.Sets to timer(),
        BlockFormat.Flow to timer(),
      )
    cases.forEach { (format, timer) ->
      assertNull(timedBlockSeconds(format, timer), "$format $timer")
    }
  }
}
