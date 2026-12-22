package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/**
 * Full-screen empty state of DESIGN.md: a [ShapedIcon] of `emptyStateIcon` size on its tonal
 * container, a title and a short explanation.
 *
 * [icon] says what is missing or what to do next, so every caller has to choose one. [titleStyle]
 * is for a screen that needs a smaller title to keep its explanation visible. In a low window the
 * anchor is smaller, so the text stays visible above the actions of the screen.
 */
@Composable
fun EmptyState(
  title: String,
  body: String,
  icon: ImageVector,
  modifier: Modifier = Modifier,
  titleStyle: TextStyle = MaterialTheme.typography.displaySmall,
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
    ShapedIcon(
      icon = icon,
      size = anchorSize,
      modifier = Modifier.testTag(EmptyStateTags.ICON),
    )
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
    Surface {
      EmptyState(
        title = "No workouts yet",
        body = "Generate your first session.",
        icon = AppIcons.Dumbbell,
      )
    }
  }
}
