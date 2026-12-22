package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.math.max
import kotlin.math.min

private const val AA_TEXT = 4.5f
private const val FLARE = 0.05f

/**
 * Gradient stops of the hero card. The end is `tertiaryContainer` when `onPrimaryContainer` text
 * stays readable on it (4.5:1); otherwise `secondaryContainer`. In the SPEC_2025 dark scheme
 * tertiaryContainer is a light tone while onPrimaryContainer is white, so dark uses the fallback.
 *
 * Why a fallback instead of a darker tertiary: the brand scheme stays generated from the seed, and
 * the card keeps one text colour over both stops. Owner decision on #195: keep the fallback in
 * dark.
 */
internal fun heroGradient(scheme: ColorScheme): List<Color> {
  val text = scheme.onPrimaryContainer
  val end =
    if (contrast(text, scheme.tertiaryContainer) >= AA_TEXT) scheme.tertiaryContainer
    else scheme.secondaryContainer
  return listOf(scheme.primaryContainer, end)
}

internal fun contrast(a: Color, b: Color): Float {
  val la = a.luminance()
  val lb = b.luminance()
  return (max(la, lb) + FLARE) / (min(la, lb) + FLARE)
}

/**
 * The one main card of a screen (workout of the day, current block): a `primaryContainer` →
 * `tertiaryContainer` gradient (see [heroGradient]) with `onPrimaryContainer` content. Everything
 * else is an island.
 */
@Composable
fun HeroCard(
  modifier: Modifier = Modifier,
  horizontalPadding: Dp = AppTheme.spacing.xl,
  onClick: (() -> Unit)? = null,
  onClickLabel: String? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val gradient = Brush.linearGradient(heroGradient(colors))
  CompositionLocalProvider(LocalContentColor provides colors.onPrimaryContainer) {
    Column(
      modifier =
        modifier
          .fillMaxWidth()
          .clip(MaterialTheme.shapes.extraLarge)
          .then(
            onClick?.let { action ->
              Modifier.clickable(role = Role.Button, onClickLabel = onClickLabel) { action() }
            } ?: Modifier,
          )
          .background(gradient)
          .padding(horizontal = horizontalPadding, vertical = AppTheme.spacing.xl),
      verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
      content = content,
    )
  }
}

@Preview
@Composable
private fun HeroCardPreview() {
  AppTheme {
    Surface {
      HeroCard {
        Text("Workout of the day", style = MaterialTheme.typography.labelLarge)
        Text("Air Runner Intervals", style = MaterialTheme.typography.headlineSmallEmphasized)
      }
    }
  }
}
