package com.nullnumber1.aifit.features.history.progress

import kotlin.test.Test
import kotlin.test.assertEquals

class MetconPatternTest {

  private val rounds = UnitWords("round", "rounds")
  private val reps = UnitWords("rep", "reps")
  private val reversed = "%2${'$'}s %1${'$'}s"

  @Test
  fun `resource pattern controls the order of a value and its unit`() {
    assertEquals("s 255", MetconUnit.Seconds.formatValue(255f, "min", "s", rounds, reps, reversed))
    assertEquals("min 4", MetconUnit.Seconds.formatValue(240f, "min", "s", rounds, reps, reversed))
    assertEquals("rounds 5", MetconUnit.Rounds.formatValue(5f, "min", "s", rounds, reps, reversed))
  }

  @Test
  fun `rounds and extra reps follow the pattern too`() {
    assertEquals(
      "reps 12 rounds 5",
      MetconUnit.RoundsAndReps.formatValue(5.12f, "min", "s", rounds, reps, reversed),
    )
  }
}
