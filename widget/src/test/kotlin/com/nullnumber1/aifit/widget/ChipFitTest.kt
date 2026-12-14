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
  fun `budget twelve keeps the first label when the count does not fit`() {
    assertEquals(listOf("Warm-up"), fitChipLabels(labels, ::moreLabel, 12))
  }

  @Test
  fun `budget five leaves the chip row empty`() {
    assertEquals(emptyList(), fitChipLabels(labels, ::moreLabel, 5))
  }

  @Test
  fun `count label is recomputed after a trailing label is dropped`() {
    val many = List(12) { "Strength" }

    assertEquals(listOf("Strength", "11 more"), fitChipLabels(many, ::moreLabel, 25))
  }

  @Test
  fun `narrow budget never replaces the only kind with a count chip`() {
    val budget = ((110f - 2 * 8f) / 6f).toInt()

    assertEquals(15, budget)
    assertEquals(listOf("Warm-up"), fitChipLabels(listOf("Warm-up"), ::moreLabel, budget, 4))
  }
}
