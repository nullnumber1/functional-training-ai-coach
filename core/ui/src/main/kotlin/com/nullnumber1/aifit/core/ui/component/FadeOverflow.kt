package com.nullnumber1.aifit.core.ui.component

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/** Marks text whose overflow is intentionally faded, so layout guards can skip it. */
val FadedOverflow = SemanticsPropertyKey<Boolean>("FadedOverflow")

private fun SemanticsPropertyReceiver.markFadedOverflow() {
  this[FadedOverflow] = true
}

/**
 * Fades the last [AppTheme.spacing.xl] of content at the chosen edge into the background instead of
 * drawing an ellipsis (DESIGN.md: truncation is layout, not visible markup). [overflowing] comes
 * from `onTextLayout { it.hasVisualOverflow }` for text, or from the scroll state for a viewport,
 * so content that fits is never faded.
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
        FadeOverflowOrientation.Bottom,
        FadeOverflowOrientation.Top -> {
          val height = fade.coerceAtMost(size.height)
          val fromTop = orientation == FadeOverflowOrientation.Top
          val start = if (fromTop) 0f else size.height - height
          drawRect(
            brush =
              Brush.verticalGradient(
                if (fromTop) listOf(Color.Transparent, Color.Black)
                else listOf(Color.Black, Color.Transparent),
                startY = start,
                endY = start + height,
              ),
            topLeft = Offset(0f, start),
            size = Size(size.width, height),
            blendMode = BlendMode.DstIn,
          )
        }
      }
    }

/**
 * Fades scrollable content into the composited [TonalBackground] at the bottom edge. The same
 * background layers are redrawn over the content in thin bands at increasing alpha, using source-
 * over only; the DstIn mask in [fadeOverflow] composites through an offscreen layer, which does not
 * render identically on every platform. [backgroundSize] and [backgroundOffset] place the
 * background in the viewport's coordinates, so the fade ends on the exact pixels below it,
 * including any container tint.
 */
fun Modifier.fadeOverflowToBackground(
  overflowing: Boolean,
  background: TonalBackgroundPainter,
  backgroundSize: Size,
  backgroundOffset: Offset,
): Modifier =
  this.semantics { if (overflowing) markFadedOverflow() }
    .drawWithContent {
      drawContent()
      if (!overflowing) return@drawWithContent
      val fade = AppTheme.spacing.xl.toPx()
      val height = fade.coerceAtMost(size.height)
      val top = size.height - height
      val shift = Offset(-backgroundOffset.x, -backgroundOffset.y)
      val steps = 32
      for (step in 0 until steps) {
        val bandTop = top + height * step / steps
        val bandBottom = top + height * (step + 1) / steps
        clipRect(left = 0f, top = bandTop, right = size.width, bottom = bandBottom) {
          background.draw(this, alpha = (step + 1f) / steps, size = backgroundSize, offset = shift)
        }
      }
    }
