package com.nullnumber1.aifit.core.ui.testing

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.math.max
import kotlin.math.min

/**
 * WCAG 2.x contrast: relative luminance of linearised sRGB, then (L1 + FLARE) / (L2 + FLARE).
 * Shared by the theme's role-pair checks and the screen-level log-table check so the formula cannot
 * drift between them.
 */
fun contrastRatio(foreground: Color, background: Color): Double {
  val first = foreground.luminance().toDouble()
  val second = background.luminance().toDouble()
  return (max(first, second) + FLARE) / (min(first, second) + FLARE)
}

private const val FLARE = 0.05
