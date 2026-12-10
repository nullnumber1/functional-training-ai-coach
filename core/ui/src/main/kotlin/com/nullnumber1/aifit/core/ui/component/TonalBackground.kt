package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.theme.AppTheme

private const val LIGHT_ALPHA = 0.85f
private const val DARK_ALPHA = 0.35f
private const val DARK_SURFACE_LUMINANCE = 0.5f

/**
 * Screen background: `surface` with two or three soft, static patches of the container roles. In
 * pure black the patches are off. The patches are drawn from scheme roles only, so they follow the
 * palette and the mode.
 */
@Composable
fun TonalBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
  val colors = MaterialTheme.colorScheme
  val surface = colors.surface
  val pureBlack = surface == Color.Black
  val alpha = if (surface.luminance() < DARK_SURFACE_LUMINANCE) DARK_ALPHA else LIGHT_ALPHA
  val patches =
    listOf(
      Patch(colors.primaryContainer.copy(alpha = alpha), x = 1.0f, y = 0.0f, radius = 0.85f),
      Patch(colors.tertiaryContainer.copy(alpha = alpha), x = 0.0f, y = 0.55f, radius = 0.7f),
      Patch(colors.secondaryContainer.copy(alpha = alpha), x = 0.9f, y = 1.0f, radius = 0.75f),
    )
  CompositionLocalProvider(LocalContentColor provides colors.onSurface) {
    Box(
      modifier =
        modifier.drawBehind {
          drawRect(surface)
          if (!pureBlack) patches.forEach { drawPatch(it) }
        },
      content = content,
    )
  }
}

private data class Patch(val color: Color, val x: Float, val y: Float, val radius: Float)

private fun DrawScope.drawPatch(patch: Patch) {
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
