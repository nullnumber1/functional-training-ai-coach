package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.graphics.shapes.RoundedPolygon
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/** Colour role, glyph and shape of a block kind; the one source for every screen (DESIGN.md). */
@Immutable
data class BlockKindStyle(
  val container: Color,
  val content: Color,
  val icon: ImageVector,
  val shape: RoundedPolygon,
)

/**
 * Warm-up is `tertiary` with a flame, Strength `primary` with a dumbbell, Metcon `secondary` with a
 * bolt, Mobility `tertiaryContainer` with a stretch. Each kind also has its own polygon, so kinds
 * stay distinct without relying on colour alone.
 */
@Composable
fun BlockKind.style(): BlockKindStyle {
  val colors = MaterialTheme.colorScheme
  return when (this) {
    BlockKind.Warmup ->
      BlockKindStyle(
        colors.tertiary,
        colors.onTertiary,
        AppIcons.LocalFireDepartment,
        MaterialShapes.Sunny,
      )
    BlockKind.Strength ->
      BlockKindStyle(
        colors.primary,
        colors.onPrimary,
        AppIcons.Dumbbell,
        MaterialShapes.Cookie9Sided,
      )
    BlockKind.Metcon ->
      BlockKindStyle(colors.secondary, colors.onSecondary, AppIcons.Bolt, MaterialShapes.Pentagon)
    BlockKind.Mobility ->
      BlockKindStyle(
        colors.tertiaryContainer,
        colors.onTertiaryContainer,
        AppIcons.SelfImprovement,
        MaterialShapes.Clover4Leaf,
      )
  }
}

/** [ShapedIcon] of a block kind in its role colours. */
@Composable
fun BlockKindIcon(
  kind: BlockKind,
  modifier: Modifier = Modifier,
  size: Dp = AppTheme.sizes.shapedIcon,
) {
  val style = kind.style()
  ShapedIcon(
    icon = style.icon,
    shape = style.shape,
    containerColor = style.container,
    contentColor = style.content,
    size = size,
    modifier = modifier,
  )
}

@Preview
@Composable
private fun BlockKindIconPreview() {
  AppTheme { Surface { Row { BlockKind.entries.forEach { BlockKindIcon(it) } } } }
}
