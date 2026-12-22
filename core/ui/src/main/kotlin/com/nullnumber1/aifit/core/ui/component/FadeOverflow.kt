package com.nullnumber1.aifit.core.ui.component

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/** Marks text whose overflow is intentionally faded, so layout guards can skip it. */
val FadedOverflow = SemanticsPropertyKey<Boolean>("FadedOverflow")

/**
 * True while [fadeOverflowToBackground] fades the top edge of its viewport. The key belongs to the
 * scroll edge, not to truncation: [FadedOverflow] stays reserved for faded text.
 */
val ScrollEdgeFadeTop = SemanticsPropertyKey<Boolean>("ScrollEdgeFadeTop")

/** True while [fadeOverflowToBackground] fades the bottom edge of its viewport. */
val ScrollEdgeFadeBottom = SemanticsPropertyKey<Boolean>("ScrollEdgeFadeBottom")

private fun SemanticsPropertyReceiver.markFadedOverflow() {
  this[FadedOverflow] = true
}

/**
 * Fades the last [AppTheme.spacing.xl] of clipped text into the background instead of drawing an
 * ellipsis (DESIGN.md: truncation is layout, not visible markup). [overflowing] comes from
 * `onTextLayout { it.hasVisualOverflow }`, so text that fits is never faded.
 */
fun Modifier.fadeOverflow(
  overflowing: Boolean,
  orientation: FadeOverflowOrientation,
): Modifier =
  this.semantics { if (overflowing) markFadedOverflow() }
    .graphicsLayer {
      compositingStrategy = CompositingStrategy.Offscreen
    }
    .drawWithContent {
      drawContent()
      if (!overflowing) return@drawWithContent
      val fade = AppTheme.spacing.xl.toPx()
      when (orientation) {
        FadeOverflowOrientation.End -> {
          val width = fade.coerceAtMost(size.width)
          val rtl = layoutDirection == LayoutDirection.Rtl
          val brush =
            if (rtl) {
              Brush.horizontalGradient(
                listOf(Color.Transparent, Color.Black),
                startX = 0f,
                endX = width,
              )
            } else {
              Brush.horizontalGradient(
                listOf(Color.Black, Color.Transparent),
                startX = size.width - width,
                endX = size.width,
              )
            }
          drawRect(
            brush = brush,
            topLeft = Offset(if (rtl) 0f else size.width - width, 0f),
            size = Size(width, size.height),
            blendMode = BlendMode.DstIn,
          )
        }
        FadeOverflowOrientation.Bottom -> {
          val height = fade.coerceAtMost(size.height)
          drawRect(
            brush =
              Brush.verticalGradient(
                listOf(Color.Black, Color.Transparent),
                startY = size.height - height,
                endY = size.height,
              ),
            topLeft = Offset(0f, size.height - height),
            size = Size(size.width, height),
            blendMode = BlendMode.DstIn,
          )
        }
      }
    }

/**
 * Fades scrollable content into the composited [TonalBackground] at a viewport edge. The same
 * background layers are redrawn over the content in thin bands, using source-over only; the DstIn
 * mask in [fadeOverflow] composites through an offscreen layer, which does not render identically
 * on every platform. [backgroundSize] and [backgroundOffset] place the background in the viewport's
 * coordinates, so the fade ends on the exact pixels behind it, including any container tint. With
 * [fromTop] the fade runs from the top edge instead of the bottom one.
 *
 * Contract for the adjacent container (a header above a [fromTop] fade or a pinned area below the
 * bottom one): it must be transparent over the same [TonalBackground]. Anything it paints at the
 * boundary, such as a `scrolledContainerColor` or an opaque `Surface`, leaves a hard line where the
 * fade ends. Only content that is opaque on purpose may touch the boundary row.
 *
 * The fade is drawn only while [overflowing]: at the end of the scroll the content already reaches
 * the edge and must not be dimmed.
 */
fun Modifier.fadeOverflowToBackground(
  overflowing: Boolean,
  background: TonalBackgroundPainter,
  backgroundSize: Size,
  backgroundOffset: Offset,
  fromTop: Boolean = false,
): Modifier {
  val shift = Offset(-backgroundOffset.x, -backgroundOffset.y)
  return scrollEdgeFade(overflowing, fromTop) { alpha ->
    background.draw(this, alpha = alpha, size = backgroundSize, offset = shift)
  }
}

/**
 * The same fade for a screen on a single colour, such as the run screen. [color] is read while
 * drawing, so during a colour animation every frame of the fade ends in the colour of that frame.
 */
fun Modifier.fadeOverflowToColor(
  overflowing: Boolean,
  color: () -> Color,
  fromTop: Boolean = false,
): Modifier =
  scrollEdgeFade(overflowing, fromTop) { alpha ->
    drawRect(color().let { it.copy(it.alpha * alpha) })
  }

private const val FADE_STEPS = 32

/** Draws [drawBackground] over the content edge in bands that end in the full background. */
private fun Modifier.scrollEdgeFade(
  overflowing: Boolean,
  fromTop: Boolean,
  drawBackground: DrawScope.(alpha: Float) -> Unit,
): Modifier =
  this.semantics {
      if (overflowing) {
        if (fromTop) this[ScrollEdgeFadeTop] = true else this[ScrollEdgeFadeBottom] = true
      }
    }
    .drawWithContent {
      drawContent()
      if (!overflowing) return@drawWithContent
      val height = AppTheme.spacing.xl.toPx().coerceAtMost(size.height)
      val top = if (fromTop) 0f else size.height - height
      for (step in 0 until FADE_STEPS) {
        val bandTop = top + height * step / FADE_STEPS
        val bandBottom = top + height * (step + 1) / FADE_STEPS
        val alpha =
          if (fromTop) (FADE_STEPS - step).toFloat() / FADE_STEPS else (step + 1f) / FADE_STEPS
        clipRect(left = 0f, top = bandTop, right = size.width, bottom = bandBottom) {
          drawBackground(alpha)
        }
      }
    }
