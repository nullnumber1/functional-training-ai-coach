package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/**
 * Empty state used by screens that are not built yet and by real empty states: an Expressive shape
 * as the accent, a title and a short explanation.
 *
 * A caller that has a meaningful glyph passes [icon] and gets the DESIGN.md anchor, a [ShapedIcon]
 * of `emptyStateIcon` size on its tonal container; without one the plain shape stays. [titleStyle]
 * lets a screen promote the title to the content font scale of a full-screen state. In a low window
 * the anchor is smaller, so the text stays visible above the actions of the screen.
 */
@Composable
fun EmptyState(
  title: String,
  body: String,
  modifier: Modifier = Modifier,
  icon: ImageVector? = null,
  titleStyle: TextStyle = MaterialTheme.typography.headlineSmall,
) {
  val anchorSize =
    if (isLowWindow()) AppTheme.sizes.shapedIconLarge else AppTheme.sizes.emptyStateIcon
  Column(
    modifier =
      modifier
        .fillMaxSize()
        .padding(AppTheme.spacing.xl)
        .verticalScroll(rememberScrollState())
        .testTag(EmptyStateTags.ROOT),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.l, Alignment.CenterVertically),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    if (icon != null) {
      ShapedIcon(
        icon = icon,
        size = anchorSize,
        modifier = Modifier.testTag(EmptyStateTags.ICON),
      )
    } else {
      Box(
        Modifier.size(anchorSize)
          .clip(MaterialShapes.Cookie9Sided.toShape())
          .background(MaterialTheme.colorScheme.primaryContainer),
      )
    }
    Text(title, style = titleStyle, textAlign = TextAlign.Center)
    Text(
      body,
      style = MaterialTheme.typography.bodyLarge,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
  }
}

@Preview
@Composable
private fun EmptyStatePreview() {
  AppTheme {
    Surface { EmptyState(title = "No workouts yet", body = "Generate your first session.") }
  }
}
