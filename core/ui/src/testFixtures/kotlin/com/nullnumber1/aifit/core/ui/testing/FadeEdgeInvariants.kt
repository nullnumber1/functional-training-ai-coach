package com.nullnumber1.aifit.core.ui.testing

import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.core.graphics.get
import com.nullnumber1.aifit.core.ui.component.ScrollEdgeFadeBottom
import com.nullnumber1.aifit.core.ui.component.ScrollEdgeFadeTop
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** Edge of a scroll viewport whose content is faded into the background. */
enum class FadeEdge {
  Top,
  Bottom,
}

/** Per-channel tolerance: the tonal background changes slowly, a hard line does not. */
private const val CHANNEL_TOLERANCE = 2

/** Glyph antialiasing can touch the pixel next to the text bounds. */
private const val CONTENT_MARGIN_PX = 1

/**
 * Asserts that the fade at [edge] of the viewport tagged [fadeTag] ends in the pixels of the
 * container tagged [neighbourTag], which sits on that side of the viewport.
 *
 * The faded edge must be active, so this also proves that the fade is applied while the content
 * overflows. The last fade row and the facing row of the neighbour are compared column by column
 * with a tolerance of two per channel. Columns where a text or an interactive element of the
 * neighbour touches the boundary are skipped: a title or a button may legitimately be opaque there,
 * while the container behind it must stay transparent over the same `TonalBackground`.
 *
 * When the neighbour does not start directly at the viewport (a gap of the screen's own spacing),
 * the row just outside the fade is compared instead: it is the background the fade must end in.
 *
 * The bands of the fade are checked as well, see [assertFadeBandsOnWholePixels].
 */
fun ComposeTestRule.assertFadeMeetsNeighbour(
  fadeTag: String,
  neighbourTag: String,
  edge: FadeEdge,
) {
  waitForIdle()
  val fadeNode = onNodeWithTag(fadeTag, useUnmergedTree = true).fetchSemanticsNode()
  val neighbourNode = onNodeWithTag(neighbourTag, useUnmergedTree = true).fetchSemanticsNode()
  check(fadeNode.isFadedAt(edge)) {
    "$fadeTag is not faded at the $edge edge although its content overflows"
  }
  val fade = fadeNode.boundsInRoot
  val neighbour = neighbourNode.boundsInRoot
  check(neighbour.isValid()) { "$neighbourTag has no bounds: $neighbour" }
  when (edge) {
    FadeEdge.Top ->
      check(neighbour.bottom <= fade.top + 1f) {
        "$neighbourTag must sit above $fadeTag: neighbour $neighbour, fade $fade"
      }
    FadeEdge.Bottom ->
      check(neighbour.top >= fade.bottom - 1f) {
        "$neighbourTag must sit below $fadeTag: neighbour $neighbour, fade $fade"
      }
  }
  val bitmap = onRoot().captureToImage().asAndroidBitmap()
  val fadeRow =
    when (edge) {
      FadeEdge.Top -> ceil(fade.top).toInt()
      FadeEdge.Bottom -> floor(fade.bottom).toInt() - 1
    }.coerceIn(0, bitmap.height - 1)
  val neighbourRow =
    when (edge) {
      FadeEdge.Top -> floor(neighbour.bottom).toInt() - 1
      FadeEdge.Bottom -> ceil(neighbour.top).toInt()
    }.coerceIn(0, bitmap.height - 1)
  val outsideRow = if (edge == FadeEdge.Top) fadeRow - 1 else fadeRow + 1
  val adjacent = abs(neighbourRow - outsideRow) <= 1
  val comparisonRow = if (adjacent) neighbourRow else outsideRow
  check(comparisonRow in 0 until bitmap.height) {
    "$fadeTag touches the window edge, there is no row outside it to compare with"
  }
  val contentColumns = if (adjacent) neighbourNode.contentColumns(comparisonRow) else emptyList()
  val left = max(0, ceil(fade.left).toInt())
  val right = min(bitmap.width, floor(fade.right).toInt())
  var compared = 0
  var mismatched = 0
  var worst = 0
  var worstX = -1
  for (x in left until right) {
    if (contentColumns.any { x in it }) continue
    compared++
    val delta = channelDelta(bitmap[x, fadeRow], bitmap[x, comparisonRow])
    if (delta > CHANNEL_TOLERANCE) {
      mismatched++
      if (delta > worst) {
        worst = delta
        worstX = x
      }
    }
  }
  check(compared > 0) { "no column of $fadeTag could be compared with $neighbourTag" }
  check(mismatched == 0) {
    "$fadeTag does not meet $neighbourTag at the $edge edge: $mismatched of $compared columns " +
      "differ by more than $CHANNEL_TOLERANCE, worst $worst at x=$worstX " +
      "(fade row $fadeRow, compared row $comparisonRow)"
  }
  assertFadeBandsOnWholePixels()
}

/** Asserts that [edge] of [fadeTag] is not faded, for example at the end of the scroll. */
fun ComposeTestRule.assertNoFadeAtEdge(fadeTag: String, edge: FadeEdge) {
  waitForIdle()
  val node = onNodeWithTag(fadeTag, useUnmergedTree = true).fetchSemanticsNode()
  check(!node.isFadedAt(edge)) { "$fadeTag is still faded at the $edge edge" }
}

/**
 * The edge contract of one screen: scroll to the middle, check that [edge] meets [neighbourTag],
 * then scroll past the edge's end and check that the fade is gone. Pass [knownIssue] only for a
 * violation that has its own ticket; the pixel check is then skipped and the ticket number keeps
 * the exception visible in the test source.
 */
fun ComposeTestRule.assertScrollEdgeFade(
  fadeTag: String,
  neighbourTag: String,
  edge: FadeEdge,
  knownIssue: Int? = null,
) {
  scrollToMiddle(fadeTag)
  if (knownIssue == null) assertFadeMeetsNeighbour(fadeTag, neighbourTag, edge)
  when (edge) {
    FadeEdge.Top -> {
      scrollToStart(fadeTag)
      assertNoFadeAtEdge(fadeTag, FadeEdge.Top)
    }
    FadeEdge.Bottom -> {
      scrollToEnd(fadeTag)
      assertNoFadeAtEdge(fadeTag, FadeEdge.Bottom)
    }
  }
}

/**
 * Scrolls the viewport tagged [fadeTag] until its top edge cuts [target] through the middle, so a
 * screenshot shows the content inside the top fade.
 */
fun ComposeTestRule.scrollUnderTopEdge(fadeTag: String, target: () -> SemanticsNode) {
  waitForIdle()
  val viewport = onNodeWithTag(fadeTag, useUnmergedTree = true).fetchSemanticsNode()
  // Bounds in root are clipped to the viewport, so the middle is taken from the whole node.
  fun distance() =
    target().let { it.positionInRoot.y + it.size.height / 2f } - viewport.boundsInRoot.top
  val action =
    scrollableUnder(fadeTag).config[SemanticsActions.ScrollBy].action
      ?: error("$fadeTag has no ScrollBy")
  // Fetching the target synchronizes with the UI thread, so it cannot happen on it.
  val before = distance()
  runOnIdle { action(0f, before) }
  waitForIdle()
  check(abs(distance()) <= 1f) { "$fadeTag cannot scroll its top edge to the target" }
}

/** Scrolls the viewport tagged [tag] until half of its scroll range lies behind it. */
private fun ComposeTestRule.scrollToMiddle(tag: String) {
  val reached = scrollInSteps(tag, forward = true) { value, max -> value >= max / 2f }
  check(reached) { "$tag could not be scrolled to the middle of its content" }
}

/** Scrolls the viewport tagged [tag] to the end of its content. */
private fun ComposeTestRule.scrollToEnd(tag: String) {
  scrollInSteps(tag, forward = true) { value, max -> value >= max }
}

/** Scrolls the viewport tagged [tag] back to the start of its content. */
private fun ComposeTestRule.scrollToStart(tag: String) {
  scrollInSteps(tag, forward = false) { value, _ -> value <= 0f }
}

/**
 * Upper bound of scroll steps; a screen of this app is far shorter than this many half viewports.
 */
private const val MAX_SCROLL_STEPS = 200

/**
 * Scrolls by half a viewport at a time until [done]. The axis range is compared only with itself: a
 * scroll container reports pixels, a lazy list reports item positions, so a single jump computed
 * from the range would land at a different place in a lazy list. Stepping in pixels through the
 * `ScrollBy` action also lets a collapsing top bar take its share first, as a real drag does.
 *
 * @return whether [done] was reached before the content stopped moving.
 */
private fun ComposeTestRule.scrollInSteps(
  tag: String,
  forward: Boolean,
  done: (value: Float, max: Float) -> Boolean,
): Boolean {
  waitForIdle()
  val viewport = onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()
  val step = viewport.boundsInRoot.height / 2f * if (forward) 1f else -1f
  check(step != 0f) { "$tag has no height" }
  var stalled = 0
  repeat(MAX_SCROLL_STEPS) {
    val node = scrollableUnder(tag)
    val range = node.config[SemanticsProperties.VerticalScrollAxisRange]
    val value = range.value()
    val max = range.maxValue()
    check(max.isFinite() && max > 0f) { "$tag has nothing to scroll: $range" }
    if (done(value, max)) return true
    val action = node.config[SemanticsActions.ScrollBy].action ?: error("$tag has no ScrollBy")
    // The action refuses a scroll the container cannot take: the content is already at its end.
    if (!action(0f, step)) return false
    waitForIdle()
    val after = scrollableUnder(tag).config[SemanticsProperties.VerticalScrollAxisRange].value()
    // A collapsing top bar may take a whole step without moving the content; two still steps in
    // a row mean the content is at its end.
    stalled = if (after == value) stalled + 1 else 0
    if (stalled == 2) return done(after, max)
  }
  return false
}

private fun ComposeTestRule.scrollableUnder(tag: String): SemanticsNode =
  onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().scrollable()
    ?: error("$tag is not scrollable")

private fun SemanticsNode.scrollable(): SemanticsNode? {
  if (
    config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null &&
      config.getOrNull(SemanticsActions.ScrollBy) != null
  ) {
    return this
  }
  children.forEach { child ->
    child.scrollable()?.let {
      return it
    }
  }
  return null
}

private fun SemanticsNode.isFadedAt(edge: FadeEdge): Boolean =
  config.getOrNull(
    when (edge) {
      FadeEdge.Top -> ScrollEdgeFadeTop
      FadeEdge.Bottom -> ScrollEdgeFadeBottom
    },
  ) == true

/** Columns of the content drawn by [this] subtree across [row], with a small margin. */
private fun SemanticsNode.contentColumns(row: Int): List<IntRange> =
  nodes()
    .filter { it.drawsContent() && it.boundsInRoot.isValid() }
    .filter {
      row >= floor(it.boundsInRoot.top).toInt() && row <= ceil(it.boundsInRoot.bottom).toInt()
    }
    .map {
      (it.boundsInRoot.left.toInt() - CONTENT_MARGIN_PX)..(it.boundsInRoot.right.toInt() +
          CONTENT_MARGIN_PX)
    }

private fun SemanticsNode.nodes(): List<SemanticsNode> =
  listOf(this) + children.flatMap { it.nodes() }

/** Text, icons and controls paint over the container; layout nodes do not. */
private fun SemanticsNode.drawsContent(): Boolean =
  config.getOrNull(SemanticsProperties.Text)?.isNotEmpty() == true ||
    config.getOrNull(SemanticsProperties.ContentDescription)?.isNotEmpty() == true ||
    config.getOrNull(SemanticsProperties.EditableText) != null ||
    config.getOrNull(SemanticsProperties.Role) != null ||
    config.getOrNull(SemanticsActions.OnClick) != null ||
    config.getOrNull(SemanticsActions.SetText) != null

private fun channelDelta(first: Int, second: Int): Int =
  maxOf(
    abs((first shr 16 and 0xFF) - (second shr 16 and 0xFF)),
    abs((first shr 8 and 0xFF) - (second shr 8 and 0xFF)),
    abs((first and 0xFF) - (second and 0xFF)),
  )
