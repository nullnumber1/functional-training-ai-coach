package com.nullnumber1.aifit.core.ui.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Timing contract of the blanket wave: a staggered rise, one collective fall, then a pause. */
class LoadingDotsMotionTest {

  @Test
  fun `motion turned off leaves every dot without an animation`() {
    repeat(LoadingDotsMotion.DOT_COUNT) { index ->
      assertNull(LoadingDotsMotion.animationSpec(index, 4f, 0f))
    }
  }

  @Test
  fun `motion enabled animates every dot for one cycle`() {
    repeat(LoadingDotsMotion.DOT_COUNT) { index ->
      val spec = LoadingDotsMotion.animationSpec(index, 4f, 1f)
      assertNotNull(spec)
      assertEquals(LoadingDotsMotion.CYCLE_MS, checkNotNull(spec).config.durationMillis)
    }
  }

  @Test
  fun `rise moves from the first dot to the last and all fall together`() {
    assertEquals(0, LoadingDotsMotion.riseStart(0))
    assertEquals(LoadingDotsMotion.STAGGER_MS, LoadingDotsMotion.riseStart(1))
    assertEquals(2 * LoadingDotsMotion.STAGGER_MS, LoadingDotsMotion.riseStart(2))
    assertEquals(
      LoadingDotsMotion.FALL_START_MS,
      LoadingDotsMotion.riseEnd(LoadingDotsMotion.DOT_COUNT - 1),
    )
    assertEquals(LoadingDotsMotion.RISE_MS, LoadingDotsMotion.riseEnd(0))
    assertEquals(
      LoadingDotsMotion.FALL_START_MS + LoadingDotsMotion.FALL_MS,
      LoadingDotsMotion.FALL_END_MS,
    )
    assertEquals(true, LoadingDotsMotion.FALL_END_MS < LoadingDotsMotion.CYCLE_MS)
  }
}
