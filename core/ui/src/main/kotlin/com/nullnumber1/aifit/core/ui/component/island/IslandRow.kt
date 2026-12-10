package com.nullnumber1.aifit.core.ui.component.island

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.component.FadeOverflowOrientation
import com.nullnumber1.aifit.core.ui.component.fadeOverflow
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/**
 * Settings row with a transparent container: the island supplies the surface and the shape.
 * [supportingMaxLines] clips long free text (a seed, a URL) with a fade, never an ellipsis.
 */
@Composable
fun IslandRow(
  headline: String,
  modifier: Modifier = Modifier,
  /** Applied to the headline text, e.g. a shared-element modifier. */
  headlineModifier: Modifier = Modifier,
  supporting: String? = null,
  leading: ImageVector? = null,
  trailing: (@Composable () -> Unit)? = null,
  onClick: (() -> Unit)? = null,
  supportingMaxLines: Int = Int.MAX_VALUE,
  headlineStyle: TextStyle = MaterialTheme.typography.bodyLarge,
  /** Replaces the plain [leading] icon, e.g. with a `ShapedIcon` anchor. */
  leadingContent: (@Composable () -> Unit)? = null,
  /** Structured content under [supporting], e.g. a row of `DoseChip`s. */
  supportingContent: (@Composable () -> Unit)? = null,
) {
  var supportingOverflowing by remember { mutableStateOf(false) }
  val supportingText: (@Composable () -> Unit)? =
    if (supporting != null) {
      {
        Text(
          text = supporting,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = supportingMaxLines,
          // One line is clipped by width, not at a word boundary: the fade must land on ink.
          softWrap = supportingMaxLines != 1,
          overflow = TextOverflow.Clip,
          onTextLayout = { supportingOverflowing = it.hasVisualOverflow },
          modifier =
            Modifier.fadeOverflow(
              supportingOverflowing,
              if (supportingMaxLines == 1) FadeOverflowOrientation.End
              else FadeOverflowOrientation.Bottom,
            ),
        )
      }
    } else null
  ListItem(
    supportingContent =
      if (supportingContent != null) {
        {
          Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
            supportingText?.invoke()
            supportingContent()
          }
        }
      } else supportingText,
    leadingContent =
      leadingContent
        ?: if (leading != null) {
          {
            Icon(
              imageVector = leading,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        } else null,
    trailingContent = trailing,
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    modifier =
      modifier
        .heightIn(min = AppTheme.sizes.touchTarget)
        .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
  ) {
    Text(text = headline, style = headlineStyle, modifier = headlineModifier)
  }
}

@Preview(name = "Island row variants")
@Composable
private fun IslandRowPreview() {
  AppTheme {
    Surface {
      Column {
        IslandRow(
          headline = "Duration",
          supporting = "45 minutes",
          leading = Icons.Default.Settings,
        )
        IslandRow(headline = "Note", trailing = { Text("Add") }, onClick = {})
      }
    }
  }
}
