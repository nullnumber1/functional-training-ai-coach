package com.nullnumber1.aifit.core.ui.testing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.graphics.Region
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onRoot
import androidx.core.graphics.createBitmap
import kotlin.math.abs
import kotlin.math.roundToInt

/** The bands of a scroll-edge fade are about two pixels high; no other full-width clip is. */
private const val MAX_BAND_HEIGHT_PX = 5f

/** Half of the bands of one fade: fewer clips mean that the fade was not recorded at all. */
private const val MIN_BANDS = 16

/** Float error of an edge that is meant to be a whole pixel. */
private const val EDGE_TOLERANCE_PX = 0.01f

/**
 * Asserts that every band of the scroll-edge fades on the screen starts and ends on a whole device
 * pixel.
 *
 * On a GPU a clip that ends in the middle of a pixel covers that row fully for a rectangle and
 * partly for a gradient circle, so the row loses a part of the background patches and shows as a
 * light line (#662). The software renderer under Robolectric rounds such a clip and never shows the
 * line, so pixels cannot witness it here: the clips are read from the canvas instead.
 */
fun ComposeTestRule.assertFadeBandsOnWholePixels() {
  val bands = fadeBands()
  check(bands.size >= MIN_BANDS) { "only ${bands.size} fade bands were drawn: $bands" }
  val broken =
    bands
      .flatMap { listOf(it.top, it.bottom) }
      .distinct()
      .filter {
        abs(it - it.roundToInt()) > EDGE_TOLERANCE_PX
      }
  check(broken.isEmpty()) { "fade bands end inside a pixel row, at y=$broken" }
}

/** Fade bands of the current screen in device pixels, in drawing order. */
private fun ComposeTestRule.fadeBands(): List<RectF> {
  val root = onRoot().fetchSemanticsNode().root as ViewRootForTest
  return runOnIdle {
    val view = root.view
    val canvas = ClipRecorder(createBitmap(view.width, view.height))
    view.draw(canvas)
    canvas.clips.filter {
      it.height() > 0f && it.height() < MAX_BAND_HEIGHT_PX && it.width() > view.width / 2f
    }
  }
}

/** Records the rectangles Compose clips to; `DrawScope.clipRect` always uses this overload. */
private class ClipRecorder(bitmap: Bitmap) : Canvas(bitmap) {
  val clips = mutableListOf<RectF>()

  @Deprecated("Deprecated in Canvas, still the overload that Compose calls.")
  override fun clipRect(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    op: Region.Op,
  ): Boolean {
    // The outline of a text field cuts its label out with a difference; a fade band never does.
    if (op == Region.Op.DIFFERENCE) return clipOutRect(left, top, right, bottom)
    // Compose applies its transforms to this software canvas, so its matrix is up to date.
    val toDevice = @Suppress("DEPRECATION") matrix
    clips += RectF(left, top, right, bottom).also { toDevice.mapRect(it) }
    return super.clipRect(left, top, right, bottom)
  }
}
