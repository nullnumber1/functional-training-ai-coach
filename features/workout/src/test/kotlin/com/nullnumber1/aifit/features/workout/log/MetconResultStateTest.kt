package com.nullnumber1.aifit.features.workout.log

import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.history.MetconResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MetconResultStateTest {

  private fun state(mode: MetconInputMode, capped: Boolean = false) =
    MetconResultState(
      blockIndex = 2,
      mode = mode,
      timeCapSec = 600,
      rounds = 5,
      extraReps = 7,
      timeSec = 485,
      cappedOut = capped,
    )

  @Test
  fun `rounds and reps result keeps rounds plus extra reps`() {
    assertEquals(
      MetconResult(blockIndex = 2, rounds = 5, extraReps = 7, timeSec = null, cappedOut = false),
      state(MetconInputMode.RoundsAndReps).toResult(),
    )
  }

  @Test
  fun `time result keeps only the time`() {
    val result = state(MetconInputMode.Time).toResult()

    assertEquals(
      MetconResult(
        blockIndex = 2,
        rounds = null,
        extraReps = null,
        timeSec = 485,
        cappedOut = false,
      ),
      result,
    )
  }

  @Test
  fun `capped out time result keeps the work done instead`() {
    assertEquals(
      MetconResult(blockIndex = 2, rounds = 5, extraReps = 7, timeSec = null, cappedOut = true),
      state(MetconInputMode.Time, capped = true).toResult(),
    )
  }

  @Test
  fun `rounds result keeps only rounds`() {
    assertEquals(
      MetconResult(blockIndex = 2, rounds = 5, extraReps = null, timeSec = null, cappedOut = false),
      state(MetconInputMode.Rounds).toResult(),
    )
  }

  @Test
  fun `format selects the input mode`() {
    assertEquals(MetconInputMode.RoundsAndReps, metconModeOf(BlockFormat.Amrap))
    assertEquals(MetconInputMode.Time, metconModeOf(BlockFormat.ForTime))
    assertEquals(MetconInputMode.Rounds, metconModeOf(BlockFormat.Emom))
    assertEquals(MetconInputMode.Rounds, metconModeOf(BlockFormat.Intervals))
    assertEquals(MetconInputMode.Rounds, metconModeOf(BlockFormat.Tabata))
    assertNull(metconModeOf(BlockFormat.Sets))
    assertNull(metconModeOf(BlockFormat.Flow))
  }
}
