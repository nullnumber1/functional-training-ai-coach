package com.nullnumber1.aifit.core.ui.testing

import android.graphics.Bitmap
import android.view.View
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.core.graphics.get
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * One WCAG 2.x violation found on a rendered screen. The colours are the ones actually drawn: the
 * foreground comes from the text style or the icon glyph, the background from the pixels around the
 * glyphs. This is deliberately different from the token pairs checked by `ContrastTest`.
 */
data class ContrastFinding(
  val label: String,
  val foreground: Color,
  val background: Color,
  val ratio: Double,
  val required: Double,
  val location: Rect,
) {
  fun describe(): String =
    "$label at ${location.format()}: ${foreground.toHex()} on ${background.toHex()} is " +
      String.format(Locale.US, "%.2f", ratio) +
      ":1, below $required:1"
}

/** Model M3's `titleLarge` size; text this size or larger needs 3:1 rather than 4.5:1. */
val titleLargeFontSize: TextUnit = 22.sp

/** A node the guard can measure: its bounds in root pixels plus its drawn foreground. */
data class ContrastNode(
  val label: String,
  val bounds: Rect,
  val foreground: Color,
  val isIcon: Boolean,
  val fontSize: TextUnit = TextUnit.Unspecified,
)

/**
 * Immutable pixel view used by the pure part of the guard, so the estimation can be self-tested
 * without a device or a bitmap. Coordinates are pixels of the captured root image.
 */
class PixelGrid(val width: Int, val height: Int, private val at: (Int, Int) -> Color) {
  operator fun get(x: Int, y: Int): Color = at(x, y)
}

/** Every captured pixel is composited over white before its colour is used. */
fun Bitmap.toPixelGrid(): PixelGrid =
  PixelGrid(width, height) { x, y -> Color(get(x, y)).blendOver(Color.White) }

/** Src-over: a translucent foreground is blended onto the actual background before measuring. */
fun Color.blendOver(background: Color): Color = compositeOver(background)

/**
 * Measures one node against its real background. Returns null when the pair reaches the threshold.
 * [foreground] of `Color.Unspecified` means an icon: the glyph colour is read from the pixels.
 */
fun analyzeContrast(
  grid: PixelGrid,
  node: ContrastNode,
  largeTextFontSize: TextUnit = titleLargeFontSize,
): ContrastFinding? {
  val hasGlyphColour = node.foreground != Color.Unspecified
  val background = dominantBackground(grid, node.bounds, node.foreground.takeIf { hasGlyphColour })
  val bg = background.blendOver(BLEND_BACKDROP)
  // An icon with no drawn pixels in its bounds is off-screen or hidden: a uniform region would
  // otherwise report the background against itself as 1:1.
  val foreground =
    if (hasGlyphColour) node.foreground.blendOver(bg)
    else glyphColor(grid, node.bounds, bg)?.blendOver(bg) ?: return null
  // A snackbar or dialog can cover a node that still has semantics and bounds. Its glyph is then
  // absent from the pixels: the pair would be the overlay's, not the node's.
  if (!grid.hasGlyphPixels(node.bounds, foreground)) return null
  val required =
    if (
      node.isIcon ||
        (node.fontSize != TextUnit.Unspecified && node.fontSize.value >= largeTextFontSize.value)
    )
      AA_GRAPHICS
    else AA_TEXT
  val ratio = contrastRatio(foreground, bg)
  return if (ratio + RATIO_TOLERANCE < required)
    ContrastFinding(node.label, foreground, bg, ratio, required, node.bounds)
  else null
}

/**
 * Fails when any text node or content-described icon in the semantics tree falls below WCAG AA
 * against the pixels behind it. Call once per golden, next to [ComposeTestRule.assertScreenLayout].
 * The failure lists the node's text or tag, both colours and the ratio.
 */
fun ComposeTestRule.assertContrastGuard(largeTextFontSize: TextUnit = titleLargeFontSize) {
  waitForIdle()
  val grid = onRoot().captureToImage().asAndroidBitmap().toPixelGrid()
  // A scrollable root is taller than the golden: captureToImage holds the whole column, while
  // captureRoboImage clips it to the host view. Only measure nodes inside the visible viewport.
  val viewHeight =
    (this as? AndroidComposeTestRule<*, *>)
      ?.activity
      ?.findViewById<View>(android.R.id.content)
      ?.height
  val findings =
    onAllNodes(isRoot(), useUnmergedTree = true)
      .fetchSemanticsNodes()
      .flatMap { root ->
        val viewport =
          Rect(0f, 0f, root.size.width.toFloat(), (viewHeight ?: root.size.height).toFloat())
        root.allNodes().mapNotNull { it.toContrastNode(viewport) }
      }
      .mapNotNull { analyzeContrast(grid, it, largeTextFontSize) }
  check(findings.isEmpty()) {
    "Text and icons fall below WCAG contrast:\n" + findings.joinToString("\n") { it.describe() }
  }
}

private fun SemanticsNode.toContrastNode(viewport: Rect): ContrastNode? {
  // WCAG excludes inactive controls from the contrast requirement: a disabled button is drawn in
  // a deliberately muted role, and measuring it would flag every disabled action in the app.
  if (!boundsInRoot.measurable() || isClearedFromSemantics() || isDisabled()) return null
  if (
    boundsInRoot.left < 0f ||
      boundsInRoot.top < 0f ||
      boundsInRoot.right > viewport.right ||
      boundsInRoot.bottom > viewport.bottom
  )
    return null
  val text = config.getOrNull(SemanticsProperties.Text)
  if (!text.isNullOrEmpty()) {
    val layouts = mutableListOf<TextLayoutResult>()
    val gotLayout = config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
    if (gotLayout != true) return null
    val style = layouts.firstOrNull()?.layoutInput?.style ?: return null
    val color = style.color
    return ContrastNode(
      label = text.joinToString(" ") { it.text },
      bounds = boundsInRoot,
      foreground = color,
      isIcon = false,
      fontSize = style.fontSize,
    )
  }
  val description = config.getOrNull(SemanticsProperties.ContentDescription)
  // Content-described nodes bigger than an icon are illustrations or images: their whole-area
  // pixels are not a glyph-over-background pair, so they are not measured here.
  if (
    !description.isNullOrEmpty() &&
      boundsInRoot.width <= MAX_ICON_PX &&
      boundsInRoot.height <= MAX_ICON_PX
  ) {
    return ContrastNode(
      label = config.getOrNull(SemanticsProperties.TestTag) ?: description.joinToString(" "),
      bounds = boundsInRoot,
      foreground = Color.Unspecified,
      isIcon = true,
    )
  }
  return null
}

/** The semantic text of a measurement copy is hidden; do not measure a glyph that is not drawn. */
private fun SemanticsNode.isClearedFromSemantics(): Boolean {
  var current: SemanticsNode? = this
  while (current != null) {
    if (current.config.isClearingSemantics) return true
    current = current.parent
  }
  return false
}

private fun SemanticsNode.isDisabled(): Boolean {
  var current: SemanticsNode? = this
  while (current != null) {
    if (current.config.getOrNull(SemanticsProperties.Disabled) != null) return true
    current = current.parent
  }
  return false
}

private fun SemanticsNode.allNodes(): List<SemanticsNode> =
  listOf(this) + children.flatMap { it.allNodes() }

/**
 * Most frequent quantised colour in the node bounds, excluding pixels near a known foreground:
 * those are glyph strokes, not background. Quantisation makes anti-aliased edges collapse into the
 * flat fill around them.
 */
private fun dominantBackground(grid: PixelGrid, bounds: Rect, foreground: Color?): Color {
  val area = grid.clipped(bounds) ?: return BLEND_BACKDROP
  val counts = HashMap<Int, Int>()
  val sums = HashMap<Int, IntArray>()
  fun collect(skipGlyphs: Boolean): Color? {
    counts.clear()
    sums.clear()
    for (y in area.top until area.bottom) {
      for (x in area.left until area.right) {
        val pixel = grid[x, y]
        if (skipGlyphs && foreground != null && pixel.distanceTo(foreground) <= GLYPH_TOLERANCE)
          continue
        val r = (pixel.red * BYTE).roundToInt()
        val g = (pixel.green * BYTE).roundToInt()
        val b = (pixel.blue * BYTE).roundToInt()
        val key = (r / QUANT shl 8) or (g / QUANT shl 4) or (b / QUANT)
        counts[key] = (counts[key] ?: 0) + 1
        val sum = sums.getOrPut(key) { IntArray(3) }
        sum[0] += r
        sum[1] += g
        sum[2] += b
      }
    }
    val key = counts.maxByOrNull { it.value }?.key ?: return null
    val count = counts.getValue(key)
    val sum = sums.getValue(key)
    return Color(
      sum[0].toFloat() / count / BYTE,
      sum[1].toFloat() / count / BYTE,
      sum[2].toFloat() / count / BYTE,
    )
  }
  val plain = collect(false) ?: return BLEND_BACKDROP
  if (foreground == null || plain.distanceTo(foreground) > GLYPH_TOLERANCE) return plain
  // The glyphs dominate the tight bounds: fall back to the pixels that are not the glyph colour.
  return collect(true) ?: plain
}

/** True when at least one pixel in the bounds carries the node's own (possibly blended) colour. */
private fun PixelGrid.hasGlyphPixels(bounds: Rect, foreground: Color): Boolean {
  val area = clipped(bounds) ?: return false
  for (y in area.top until area.bottom) {
    for (x in area.left until area.right) {
      if (this[x, y].distanceTo(foreground) <= GLYPH_TOLERANCE) return true
    }
  }
  return false
}

/**
 * The glyph stroke is the pixel farthest from the surrounding fill, or null if nothing is drawn.
 */
private fun glyphColor(grid: PixelGrid, bounds: Rect, background: Color): Color? {
  val area = grid.clipped(bounds) ?: return null
  var best = background
  var bestDistance = 0f
  for (y in area.top until area.bottom) {
    for (x in area.left until area.right) {
      val pixel = grid[x, y]
      val distance = pixel.distanceTo(background)
      if (distance > bestDistance) {
        bestDistance = distance
        best = pixel
      }
    }
  }
  return best.takeIf { bestDistance > GLYPH_MIN_DISTANCE }
}

private data class Region(val left: Int, val top: Int, val right: Int, val bottom: Int)

private fun PixelGrid.clipped(bounds: Rect): Region? {
  val left = bounds.left.roundToInt().coerceIn(0, width)
  val top = bounds.top.roundToInt().coerceIn(0, height)
  val right = bounds.right.roundToInt().coerceIn(0, width)
  val bottom = bounds.bottom.roundToInt().coerceIn(0, height)
  return if (right > left && bottom > top) Region(left, top, right, bottom) else null
}

private fun Rect.measurable(): Boolean =
  width > 1f &&
    height > 1f &&
    left.isFinite() &&
    top.isFinite() &&
    right.isFinite() &&
    bottom.isFinite()

private fun Color.distanceTo(other: Color): Float =
  maxOf(abs(red - other.red), abs(green - other.green), abs(blue - other.blue))

private fun Rect.format(): String =
  "(${left.roundToInt()},${top.roundToInt()},${right.roundToInt()},${bottom.roundToInt()})"

private fun Color.toHex(): String =
  "#" +
    listOf(red, green, blue).joinToString("") { channel ->
      (channel * BYTE).roundToInt().toString(16).padStart(2, '0').uppercase(Locale.US)
    }

private const val AA_TEXT = 4.5
private const val AA_GRAPHICS = 3.0
private const val RATIO_TOLERANCE = 0.005
private const val QUANT = 16
private const val BYTE = 255f
private const val GLYPH_TOLERANCE = 8f / BYTE
private const val GLYPH_MIN_DISTANCE = 0.02f
private const val MAX_ICON_PX = 120f
private val BLEND_BACKDROP = Color.White
