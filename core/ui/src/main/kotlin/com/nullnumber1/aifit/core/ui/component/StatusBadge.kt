package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/**
 * Status as a tonal pill with `labelLarge` text and an optional leading glyph. With [fillWidth] the
 * pill spans its container and centers the label (a full-width completion status, for example).
 * Labels normally stay on one line. Set [wrapLabel] for a long label on a narrow window so it wraps
 * at word boundaries instead of being cut; the pill keeps its content width.
 */
@Composable
fun StatusBadge(
  label: String,
  tone: BadgeTone,
  modifier: Modifier = Modifier,
  icon: ImageVector? = null,
  fillWidth: Boolean = false,
  wrapLabel: Boolean = false,
  onTextLayout: ((TextLayoutResult) -> Unit)? = null,
) {
  val (container, content) = tone.colors()
  Surface(
    color = container,
    contentColor = content,
    shape = MaterialTheme.shapes.extraLarge,
    modifier = modifier,
  ) {
    Row(
      modifier =
        Modifier.padding(horizontal = AppTheme.spacing.s, vertical = AppTheme.spacing.xs)
          .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier),
      horizontalArrangement =
        Arrangement.spacedBy(
          AppTheme.spacing.xs,
          if (fillWidth) Alignment.CenterHorizontally else Alignment.Start,
        ),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (icon != null) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          modifier = Modifier.size(AppTheme.spacing.l),
        )
      }
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        maxLines = if (wrapLabel) Int.MAX_VALUE else 1,
        onTextLayout = onTextLayout,
      )
    }
  }
}

@Composable
private fun BadgeTone.colors(): Pair<Color, Color> {
  val colors = MaterialTheme.colorScheme
  return when (this) {
    BadgeTone.Primary -> colors.primaryContainer to colors.onPrimaryContainer
    BadgeTone.Secondary -> colors.secondaryContainer to colors.onSecondaryContainer
    BadgeTone.Tertiary -> colors.tertiaryContainer to colors.onTertiaryContainer
    BadgeTone.Neutral -> colors.surfaceContainerHighest to colors.onSurfaceVariant
    BadgeTone.Error -> colors.errorContainer to colors.onErrorContainer
  }
}

@Preview
@Composable
private fun StatusBadgePreview() {
  AppTheme { Surface { StatusBadge("Completed", BadgeTone.Neutral, icon = Icons.Default.Check) } }
}
