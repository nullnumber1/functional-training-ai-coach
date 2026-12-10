package com.nullnumber1.aifit.core.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.island.segmentedCornerShape
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SegmentedShapeTest {

  private val large = RoundedCornerShape(20.dp)
  private val small = RoundedCornerShape(4.dp)

  @Test
  fun `a single row is large on all four corners`() =
    assertEquals(listOf(20f, 20f, 20f, 20f), corners(segmentedCornerShape(0, 1, large, small)))

  @Test
  fun `the first row has large top and small bottom corners`() =
    assertEquals(listOf(20f, 20f, 4f, 4f), corners(segmentedCornerShape(0, 3, large, small)))

  @Test
  fun `a middle row is small on all four corners`() =
    assertEquals(listOf(4f, 4f, 4f, 4f), corners(segmentedCornerShape(1, 3, large, small)))

  @Test
  fun `the last row has small top and large bottom corners`() =
    assertEquals(listOf(4f, 4f, 20f, 20f), corners(segmentedCornerShape(2, 3, large, small)))

  /** Corner radii in the order top-left, top-right, bottom-right, bottom-left. */
  private fun corners(shape: Shape): List<Float> {
    val outline = shape.createOutline(Size(100f, 100f), LayoutDirection.Ltr, Density(1f))
    check(outline is Outline.Rounded) { "Expected a rounded outline, got $outline" }
    val rect = outline.roundRect
    return listOf(
      rect.topLeftCornerRadius.x,
      rect.topRightCornerRadius.x,
      rect.bottomRightCornerRadius.x,
      rect.bottomLeftCornerRadius.x,
    )
  }
}
