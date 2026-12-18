package com.nullnumber1.aifit.features.checkin.today

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The block row keeps its dose chip trailing only while the chip takes at most two lines (#440).
 */
class TrailingChipFitsTest {

  @Test
  fun `a one-line chip trails a name that fits beside it`() {
    assertTrue(trailingChipFits(WORD, WORD, chipHeight = ONE_LINE, threeLineChipHeight = THREE))
  }

  @Test
  fun `a two-line chip still trails`() {
    assertTrue(trailingChipFits(WORD, WORD, chipHeight = TWO_LINES, threeLineChipHeight = THREE))
  }

  @Test
  fun `a chip of three lines moves under the format line`() {
    assertFalse(trailingChipFits(WORD, WORD, chipHeight = THREE, threeLineChipHeight = THREE))
  }

  @Test
  fun `a name word wider than the headline moves the chip as before`() {
    assertFalse(
      trailingChipFits(WORD + 1, WORD, chipHeight = ONE_LINE, threeLineChipHeight = THREE),
    )
  }

  private companion object {
    const val WORD = 100
    const val ONE_LINE = 40
    const val TWO_LINES = 70
    const val THREE = 100
  }
}
