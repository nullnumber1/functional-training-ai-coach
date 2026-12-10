package com.nullnumber1.aifit.widget

import com.nullnumber1.aifit.core.model.BlockKind
import kotlin.test.Test
import kotlin.test.assertEquals

class VisibleKindsTest {
  @Test
  fun `keeps all kinds when they fit`() {
    val kinds = listOf(BlockKind.Strength, BlockKind.Metcon)

    assertEquals(kinds to 0, visibleKinds(kinds, 3))
  }

  @Test
  fun `splits four kinds into three visible and one hidden`() {
    val kinds = listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Metcon, BlockKind.Mobility)

    assertEquals(kinds.take(3) to 1, visibleKinds(kinds, 3))
  }

  @Test
  fun `keeps exactly three kinds without a remainder`() {
    val kinds = listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Metcon)

    assertEquals(kinds to 0, visibleKinds(kinds, 3))
  }

  @Test
  fun `keeps a single kind without a remainder`() {
    val kinds = listOf(BlockKind.Strength)

    assertEquals(kinds to 0, visibleKinds(kinds, 1))
  }

  @Test
  fun `narrow limit leaves one kind and a remainder of three`() {
    val kinds = listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Metcon, BlockKind.Mobility)

    assertEquals(listOf(BlockKind.Warmup) to 3, visibleKinds(kinds, 1))
  }

  @Test
  fun `handles an empty list`() {
    assertEquals(emptyList<BlockKind>() to 0, visibleKinds(emptyList(), 3))
  }
}
