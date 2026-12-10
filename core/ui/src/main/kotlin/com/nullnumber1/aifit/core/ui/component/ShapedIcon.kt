package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.graphics.shapes.RoundedPolygon
import com.nullnumber1.aifit.core.ui.theme.AppTheme

private const val GLYPH_FRACTION = 0.55f

/**
 * Anchor of a row, block, status or event: an icon inside a `MaterialShapes` polygon on a tonal
 * container. Decorative by default; pass [contentDescription] only when nothing next to it says the
 * same thing.
 */
@Composable
fun ShapedIcon(
  icon: ImageVector,
  modifier: Modifier = Modifier,
  shape: RoundedPolygon = MaterialShapes.Cookie9Sided,
  containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
  contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
  size: Dp = AppTheme.sizes.shapedIcon,
  contentDescription: String? = null,
) {
  Box(
    modifier = modifier.size(size).clip(shape.toShape()).background(containerColor),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = contentDescription,
      tint = contentColor,
      modifier = Modifier.size(size * GLYPH_FRACTION),
    )
  }
}

@Preview
@Composable
private fun ShapedIconPreview() {
  AppTheme {
    Surface {
      Row {
        ShapedIcon(Icons.Default.Favorite)
        ShapedIcon(AppIcons.Dumbbell, shape = MaterialShapes.Sunny)
      }
    }
  }
}
