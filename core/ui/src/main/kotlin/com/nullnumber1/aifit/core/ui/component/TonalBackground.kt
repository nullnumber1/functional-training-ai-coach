package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.toSize
import com.nullnumber1.aifit.core.ui.theme.AppTheme

private const val LIGHT_ALPHA = 0.85f
private const val DARK_ALPHA = 0.35f
private const val DARK_SURFACE_LUMINANCE = 0.5f

/** Geometry of a [TonalBackground], for overlays that must line up with its patches. */
data class TonalBackgroundGeometry(val size: Size, val origin: Offset)

internal data class Patch(val color: Color, val x: Float, val y: Float, val radius: Float)

/** The layers [TonalBackground] paints, reusable by overlays that fade content into it. */
class TonalBackgroundPainter
internal constructor(
  private val surface: Color,
  private val pureBlack: Boolean,
  private val patches: List<Patch>,
) {
  /** Draws those layers at [alpha], sized to [size] and shifted by [offset]. */
  fun draw(scope: DrawScope, alpha: Float, size: Size, offset: Offset) {
    if (alpha <= 0f || size == Size.Zero) return
    scope.translate(offset.x, offset.y) {
      drawRect(color = surface, topLeft = Offset.Zero, size = size, alpha = alpha)
      if (!pureBlack) {
        patches.forEach { patch ->
          drawPatch(patch.copy(color = patch.color.copy(alpha = patch.color.alpha * alpha)), size)
        }
      }
    }
  }
}

/** Reads the current palette into a painter that stays in step with theme changes. */
@Composable
fun rememberTonalBackgroundPainter(): TonalBackgroundPainter {
  val colors = MaterialTheme.colorScheme
  val surface = colors.surface
  val pureBlack = surface == Color.Black
  val alpha = if (surface.luminance() < DARK_SURFACE_LUMINANCE) DARK_ALPHA else LIGHT_ALPHA
  val primary = colors.primaryContainer
  val tertiary = colors.tertiaryContainer
  val secondary = colors.secondaryContainer
  return remember(surface, pureBlack, primary, tertiary, secondary, alpha) {
    TonalBackgroundPainter(
      surface = surface,
      pureBlack = pureBlack,
      patches =
        listOf(
          Patch(primary.copy(alpha = alpha), x = 1.0f, y = 0.0f, radius = 0.85f),
          Patch(tertiary.copy(alpha = alpha), x = 0.0f, y = 0.55f, radius = 0.7f),
          Patch(secondary.copy(alpha = alpha), x = 0.9f, y = 1.0f, radius = 0.75f),
        ),
    )
  }
}

/**
 * Screen background: `surface` with two or three soft, static patches of the container roles. In
 * pure black the patches are off. The patches are drawn from scheme roles only, so they follow the
 * palette and the mode.
 */
@Composable
fun TonalBackground(
  modifier: Modifier = Modifier,
  onGeometry: ((TonalBackgroundGeometry) -> Unit)? = null,
  content: @Composable BoxScope.() -> Unit,
) {
  val painter = rememberTonalBackgroundPainter()
  val contentColor = MaterialTheme.colorScheme.onSurface
  CompositionLocalProvider(LocalContentColor provides contentColor) {
    Box(
      modifier =
        modifier
          .onGloballyPositioned { coordinates ->
            val position = coordinates.positionInWindow()
            onGeometry?.invoke(
              TonalBackgroundGeometry(coordinates.size.toSize(), Offset(position.x, position.y)),
            )
          }
          .drawBehind { painter.draw(this, alpha = 1f, size = size, offset = Offset.Zero) },
      content = content,
    )
  }
}

private fun DrawScope.drawPatch(patch: Patch, size: Size) {
  val center = Offset(size.width * patch.x, size.height * patch.y)
  val radius = size.width * patch.radius
  drawCircle(
    brush = Brush.radialGradient(listOf(patch.color, Color.Transparent), center, radius),
    radius = radius,
    center = center,
  )
}

@Preview
@Composable
private fun TonalBackgroundPreview() {
  AppTheme { TonalBackground(Modifier.fillMaxSize()) {} }
}
