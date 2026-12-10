package com.nullnumber1.aifit.features.history.progress

import kotlin.test.assertEquals
import org.junit.Test

private const val MIN = "min"
private const val SEC = "s"
private val ROUNDS = UnitWords("round", "rounds")
private val REPS = UnitWords("rep", "reps")

class MetconFormatTest {

  @Test
  fun `rounds and reps are spelled out with their units`() {
    assertEquals(
      "5 rounds 12 reps",
      MetconUnit.RoundsAndReps.formatValue(5.12f, MIN, SEC, ROUNDS, REPS),
    )
    assertEquals(
      "4 rounds 8 reps",
      MetconUnit.RoundsAndReps.formatValue(4.08f, MIN, SEC, ROUNDS, REPS),
    )
  }

  @Test
  fun `zero reps leaves only the rounds`() {
    assertEquals("5 rounds", MetconUnit.RoundsAndReps.formatValue(5f, MIN, SEC, ROUNDS, REPS))
  }

  @Test
  fun `one round and one rep use singular words`() {
    assertEquals(
      "1 round 1 rep",
      MetconUnit.RoundsAndReps.formatValue(1.01f, MIN, SEC, ROUNDS, REPS),
    )
  }

  @Test
  fun `zero rounds still keeps the reps`() {
    assertEquals(
      "0 rounds 12 reps",
      MetconUnit.RoundsAndReps.formatValue(0.12f, MIN, SEC, ROUNDS, REPS),
    )
  }

  @Test
  fun `rounds alone use the same unit words`() {
    assertEquals("1 round", MetconUnit.Rounds.formatValue(1f, MIN, SEC, ROUNDS, REPS))
    assertEquals("5 rounds", MetconUnit.Rounds.formatValue(5f, MIN, SEC, ROUNDS, REPS))
  }

  @Test
  fun `seconds keep whole minutes and seconds unchanged`() {
    assertEquals("255 s", MetconUnit.Seconds.formatValue(255f, MIN, SEC, ROUNDS, REPS))
    assertEquals("4 min", MetconUnit.Seconds.formatValue(240f, MIN, SEC, ROUNDS, REPS))
  }
}
