package com.nullnumber1.aifit.features.workout.acceptance

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import androidx.core.graphics.createBitmap
import com.nullnumber1.aifit.features.workout.run.ui.REST_BAR_TAG

private val CLOCK = Regex("""\d+:\d\d""")

/** One text as it is drawn: its left end on the baseline is at [x], [y] in the window. */
internal data class DrawnText(val text: String, val x: Float, val y: Float, val color: Int)

/**
 * Reads the rest bar as the user does. Its visible label is hidden from accessibility, and a label
 * without room is not placed, so the texts are taken from what the window really draws.
 */
internal class RestBarReader(private val compose: ComposeContentTestRule) {

  fun exists(): Boolean = compose.onAllNodesWithTag(REST_BAR_TAG).fetchSemanticsNodes().isNotEmpty()

  /** Every text drawn inside the bar. */
  fun texts(): List<DrawnText> {
    val bar =
      compose.onAllNodesWithTag(REST_BAR_TAG).fetchSemanticsNodes().singleOrNull()?.boundsInRoot
        ?: return emptyList()
    val view = (compose.onRoot().fetchSemanticsNode().root as ViewRootForTest).view
    val canvas = TextRecorder(createBitmap(view.width, view.height))
    compose.runOnUiThread { view.draw(canvas) }
    return canvas.drawn.filter { it.x in bar.left..bar.right && it.y in bar.top..bar.bottom }
  }

  /** The clock and the Skip control: everything but the label. */
  fun rest(skip: String): List<DrawnText> = texts().filter { it.isClockOr(skip) }

  /** The label, or nothing when the bar shows none. The clock proves that the bar was read. */
  fun labels(skip: String): List<String> {
    val all = texts()
    check(all.any { CLOCK.matches(it.text) }) { "setup: no clock is drawn in the rest bar: $all" }
    return all.filterNot { it.isClockOr(skip) }.map { it.text }
  }

  /** What a screen reader says for the clock of the bar. */
  fun spoken(): String =
    compose
      .onAllNodes(
        SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription) and
          hasAnyAncestor(hasTestTag(REST_BAR_TAG)),
      )
      .fetchSemanticsNodes()
      .flatMap { it.config[SemanticsProperties.ContentDescription] }
      .joinToString(" ")

  /** Skip may wrap, and then every line is drawn on its own. */
  private fun DrawnText.isClockOr(skip: String): Boolean =
    CLOCK.matches(text) || text.isBlank() || text.trim() in skip
}

/** Records the texts of a software canvas, to which Compose applies all its transforms. */
private class TextRecorder(bitmap: Bitmap) : Canvas(bitmap) {
  val drawn = mutableListOf<DrawnText>()

  override fun drawText(text: String, x: Float, y: Float, paint: Paint) {
    record(text, x, y, paint)
    super.drawText(text, x, y, paint)
  }

  override fun drawText(text: String, start: Int, end: Int, x: Float, y: Float, paint: Paint) {
    record(text.substring(start, end), x, y, paint)
    super.drawText(text, start, end, x, y, paint)
  }

  override fun drawText(
    text: CharSequence,
    start: Int,
    end: Int,
    x: Float,
    y: Float,
    paint: Paint,
  ) {
    record(text.substring(start, end), x, y, paint)
    super.drawText(text, start, end, x, y, paint)
  }

  override fun drawTextRun(
    text: CharArray,
    index: Int,
    count: Int,
    contextIndex: Int,
    contextCount: Int,
    x: Float,
    y: Float,
    isRtl: Boolean,
    paint: Paint,
  ) {
    record(String(text, index, count), x, y, paint)
    super.drawTextRun(text, index, count, contextIndex, contextCount, x, y, isRtl, paint)
  }

  override fun drawTextRun(
    text: CharSequence,
    start: Int,
    end: Int,
    contextStart: Int,
    contextEnd: Int,
    x: Float,
    y: Float,
    isRtl: Boolean,
    paint: Paint,
  ) {
    record(text.substring(start, end), x, y, paint)
    super.drawTextRun(text, start, end, contextStart, contextEnd, x, y, isRtl, paint)
  }

  /** Text outside the clip is not on the screen: the plan ends above the bar. */
  private fun record(text: String, x: Float, y: Float, paint: Paint) {
    if (!clipBounds.contains(x.toInt(), y.toInt())) return
    val point = floatArrayOf(x, y)
    // Compose applies its transforms to this software canvas, so its matrix is up to date.
    val toWindow = @Suppress("DEPRECATION") matrix
    toWindow.mapPoints(point)
    drawn += DrawnText(text, point[0], point[1], paint.color)
  }
}
