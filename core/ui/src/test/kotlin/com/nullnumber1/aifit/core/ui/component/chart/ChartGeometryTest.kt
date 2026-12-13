package com.nullnumber1.aifit.core.ui.component.chart

import androidx.compose.ui.geometry.Offset
import java.util.Locale
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test

class ChartGeometryTest {

  private val delta = 0.0001f

  @Test
  fun `line points are even and normalized`() {
    val positions = linePositions(listOf(0f, 5f, 10f), 100f, 40f)

    assertEquals(3, positions.size)
    assertOffset(Offset(0f, 40f), positions[0])
    assertOffset(Offset(50f, 20f), positions[1])
    assertOffset(Offset(100f, 0f), positions[2])
  }

  @Test
  fun `negative values are normalized too`() {
    val positions = linePositions(listOf(-10f, 0f, 10f), 60f, 20f)

    assertOffset(Offset(0f, 20f), positions[0])
    assertOffset(Offset(30f, 10f), positions[1])
    assertOffset(Offset(60f, 0f), positions[2])
  }

  @Test
  fun `flat line sits in the middle`() {
    val positions = linePositions(listOf(7f, 7f, 7f, 7f), 90f, 30f)

    assertEquals(listOf(0f, 30f, 60f, 90f), positions.map { it.x })
    assertEquals(listOf(15f, 15f, 15f, 15f), positions.map { it.y })
  }

  @Test
  fun `single point is in the center`() {
    assertEquals(listOf(Offset(50f, 20f)), linePositions(listOf(3f), 100f, 40f))
  }

  @Test
  fun `no values produce no positions`() {
    assertEquals(emptyList<Offset>(), linePositions(emptyList(), 100f, 40f))
  }

  @Test
  fun `largest bar fills the height`() {
    val heights = barHeights(listOf(1f, 2f, 4f), 100f)

    assertEquals(3, heights.size)
    assertEquals(25f, heights[0], delta)
    assertEquals(50f, heights[1], delta)
    assertEquals(100f, heights[2], delta)
  }

  @Test
  fun `a positive bar never falls below the minimum height`() {
    val heights = barHeights(listOf(0.4f, 12.4f), 100f, 8f)

    assertEquals(8f, heights[0], delta)
    assertEquals(100f, heights[1], delta)
    assertEquals(0f, barHeights(listOf(0f), 100f, 8f).single(), delta)
  }

  @Test
  fun `all zero bars have zero height`() {
    assertEquals(listOf(0f, 0f, 0f), barHeights(listOf(0f, 0f, 0f), 100f))
  }

  @Test
  fun `negative bars have no height`() {
    assertEquals(listOf(0f, 100f, 0f), barHeights(listOf(-2f, 2f, 0f), 100f))
  }

  @Test
  fun `no values produce no bars`() {
    assertEquals(emptyList<Float>(), barHeights(emptyList(), 100f))
  }

  @Test
  fun `non-finite line values are rejected`() {
    listOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY).forEach { value ->
      assertFailsWith<IllegalArgumentException> { linePositions(listOf(1f, value), 100f, 40f) }
      assertFailsWith<IllegalArgumentException> { barHeights(listOf(1f, value), 100f) }
    }
  }

  @Test
  fun `both end captions fit only with room for a gap`() {
    assertTrue(fitsBothCaptions(138f, 60f, 70f, 8f))
    assertFalse(fitsBothCaptions(137f, 60f, 70f, 8f))
    assertFalse(fitsBothCaptions(100f, 60f, 70f, 8f))
  }

  @Test
  fun `chart value label keeps the decimal representation`() {
    assertEquals("62.3", formatChartValue(62.3f, Locale.ENGLISH))
    assertEquals("72.4", formatChartValue(72.4f, Locale.ENGLISH))
  }

  private fun assertOffset(expected: Offset, actual: Offset) {
    assertEquals(expected.x, actual.x, delta)
    assertEquals(expected.y, actual.y, delta)
  }
}
