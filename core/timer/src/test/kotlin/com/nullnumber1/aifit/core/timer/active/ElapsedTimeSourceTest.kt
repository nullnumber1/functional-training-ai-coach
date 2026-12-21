package com.nullnumber1.aifit.core.timer.active

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class ElapsedTimeSourceTest {
  private var now = 0L
  private val source = ElapsedTimeSource { now }

  @Test
  fun `marks read the clock and report elapsed time`() {
    val mark = source.markNow()
    assertEquals(0L, source.nanosOf(mark))
    assertEquals(mark, source.markAt(0L))

    now = 7_000_000_000L
    assertEquals(7.seconds, mark.elapsedNow())
    assertEquals(7_000_000_000L, source.nanosOf(source.markNow()))
    assertEquals(0.seconds, source.markNow().elapsedNow())
  }

  @Test
  fun `mark arithmetic and comparison stay on the same clock`() {
    val mark = source.markAt(10_000_000_000L)
    val later = mark + 5.seconds
    val earlier = mark - 5.seconds

    assertEquals(15_000_000_000L, source.nanosOf(later))
    assertEquals(5_000_000_000L, source.nanosOf(earlier))
    assertEquals(5.seconds, later - mark)
    assertEquals((-5).seconds, earlier - mark)
    assertTrue(later > mark)
    assertTrue(earlier < mark)

    now = 20_000_000_000L
    assertEquals(10.seconds, mark.elapsedNow())
    assertEquals(5.seconds, later.elapsedNow())
  }

  @Test
  fun `marks from another source are rejected`() {
    val foreign = ElapsedTimeSource { now }.markNow()

    assertFailsWith<IllegalArgumentException> { source.nanosOf(foreign) }
    assertFailsWith<IllegalArgumentException> { source.markNow() - foreign }
    assertFailsWith<IllegalArgumentException> { source.markNow().compareTo(foreign) }
  }

  @Test
  fun `infinite durations are rejected instead of overflowing`() {
    val mark = source.markAt(0L)
    assertFailsWith<IllegalArgumentException> { mark + Duration.INFINITE }
    assertFailsWith<IllegalArgumentException> { mark - Duration.INFINITE }
  }

  @Test
  fun `a mark has passed once the clock reaches it`() {
    val mark = source.markAt(10_000_000_000L)

    now = 9_999_999_999L
    assertFalse(mark.hasPassedNow())
    assertTrue(mark.hasNotPassedNow())

    now = 10_000_000_000L
    assertTrue(mark.hasPassedNow())
    assertFalse(mark.hasNotPassedNow())

    now = 10_000_000_001L
    assertTrue(mark.hasPassedNow())
    assertFalse(mark.hasNotPassedNow())
  }
}
