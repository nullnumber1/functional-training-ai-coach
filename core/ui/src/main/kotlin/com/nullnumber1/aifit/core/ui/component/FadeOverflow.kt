package com.nullnumber1.aifit.core.ui.component

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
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
 * Fades scrollable content into [backgroundColor] at the bottom edge. The overlay is drawn with
 * plain source-over compositing, so it produces the same pixels on every platform; the DstIn mask
 * in [fadeOverflow] draws through an offscreen layer, which renders differently on macOS and Linux.
 * The start color keeps the background's RGB so the gradient cannot darken the content on the way
 * out.
 */
fun Modifier.fadeOverflowToBackground(
  overflowing: Boolean,
  backgroundColor: Color,
): Modifier =
  this.semantics { if (overflowing) markFadedOverflow() }
    .drawWithContent {
      drawContent()
      if (!overflowing) return@drawWithContent
      val fade = AppTheme.spacing.xl.toPx()
      val height = fade.coerceAtMost(size.height)
      drawRect(
        brush =
          Brush.verticalGradient(
            listOf(backgroundColor.copy(alpha = 0f), backgroundColor),
            startY = size.height - height,
            endY = size.height,
          ),
        topLeft = Offset(0f, size.height - height),
        size = Size(size.width, height),
      )
    }
