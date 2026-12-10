package com.nullnumber1.aifit.widget

import kotlin.test.Test
import kotlin.test.assertEquals

class ChipFitTest {
  private val labels = listOf("Warm-up", "Strength", "Metcon", "Mobility")

  private fun moreLabel(hidden: Int): String = "$hidden more"

  @Test
  fun `wide widget budget keeps two labels and the remaining count`() {
    val budget = ((250f - 2 * 8f) / 7f).toInt()

    assertEquals(
      listOf("Warm-up", "Strength", "2 more"),
      fitChipLabels(labels, ::moreLabel, budget),
    )
  }

  @Test
  fun `large budget keeps every label without a count`() {
    assertEquals(labels, fitChipLabels(labels, ::moreLabel, 100))
  }

  @Test
  fun `budget twelve drops the visible label until the count fits`() {
    assertEquals(listOf("4 more"), fitChipLabels(labels, ::moreLabel, 12))
  }

  @Test
  fun `budget five leaves the chip row empty`() {
    assertEquals(emptyList(), fitChipLabels(labels, ::moreLabel, 5))
  }

  @Test
  fun `count label is recomputed after a trailing label is dropped`() {
    val many = List(12) { "Strength" }

    assertEquals(listOf("12 more"), fitChipLabels(many, ::moreLabel, 12))
  }
}
