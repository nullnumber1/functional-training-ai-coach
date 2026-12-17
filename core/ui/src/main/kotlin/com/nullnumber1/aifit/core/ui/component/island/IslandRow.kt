package com.nullnumber1.aifit.core.ui.component.island

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import com.nullnumber1.aifit.core.ui.component.FadeOverflowOrientation
import com.nullnumber1.aifit.core.ui.component.breaksWord
import com.nullnumber1.aifit.core.ui.component.fadeOverflow
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/**
 * Settings row with a transparent container: the island supplies the surface and the shape.
 * [supportingMaxLines] clips long free text (a seed, a URL) with a fade, never an ellipsis.
 *
 * With [avoidCrowdedTrailing], a trailing badge that would split a word in the headline or in the
 * supporting text moves below it and lets the text take the full row width. If a word still breaks
 * beside the leading anchor, the leading anchor moves above the text too (or immediately when
 * [stackLeading] is set). The decision comes from the text's own layout; a badge that leaves every
 * word whole keeps its place at the end of the row. The decision is recomputed when either text,
 * the row width or the font scale changes. Only rows that opt in measure their width through
 * subcomposition; the rest lay out directly. A caller that already measured the row can pass
 * [availableWidth] and avoid a second nested subcomposition for the same constraints.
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
  avoidCrowdedTrailing: Boolean = false,
  stackLeading: Boolean = false,
  /** Width measured by a caller that already subcomposes; when null, this row measures itself. */
  availableWidth: Dp? = null,
  /** Observes the supporting text layout, e.g. to move a leading anchor below a broken word. */
  onSupportingTextLayout: ((TextLayoutResult) -> Unit)? = null,
) {
  val hasLeading = leading != null || leadingContent != null
  // Only rows that can move a trailing badge need the available width. BoxWithConstraints is a
  // SubcomposeLayout: wrapping every row costs an extra subcomposition and makes intrinsic
  // measurement (e.g. Modifier.height(IntrinsicSize.Min)) throw for callers that need it.
  if (avoidCrowdedTrailing && (trailing != null || hasLeading)) {
    AdaptiveIslandRow(
      headline = headline,
      headlineStyle = headlineStyle,
      supporting = supporting,
      supportingMaxLines = supportingMaxLines,
      supportingContent = supportingContent,
      leading = leading,
      leadingContent = leadingContent,
      trailing = trailing,
      onClick = onClick,
      hasLeading = hasLeading,
      stackLeading = stackLeading,
      availableWidth = availableWidth,
      onSupportingTextLayout = onSupportingTextLayout,
      modifier = modifier,
      headlineModifier = headlineModifier,
    )
  } else {
    IslandRowContent(
      headline = {
        Text(
          text = headline,
          style = headlineStyle,
          modifier = headlineModifier.islandRowHeadline(),
        )
      },
      supportingText =
        if (supporting != null) {
          { IslandRowSupportingText(supporting, supportingMaxLines, onSupportingTextLayout) }
        } else null,
      supportingContent = supportingContent,
      leading = leading,
      leadingContent = leadingContent,
      trailing = trailing,
      onClick = onClick,
      below = false,
      leadingAbove = hasLeading && stackLeading,
      modifier = modifier,
    )
  }
}

/** Measures row width to move a crowded trailing badge below or stack the leading anchor above. */
@Composable
private fun AdaptiveIslandRow(
  headline: String,
  headlineStyle: TextStyle,
  supporting: String?,
  supportingMaxLines: Int,
  supportingContent: (@Composable () -> Unit)?,
  leading: ImageVector?,
  leadingContent: (@Composable () -> Unit)?,
  trailing: (@Composable () -> Unit)?,
  onClick: (() -> Unit)?,
  hasLeading: Boolean,
  stackLeading: Boolean,
  availableWidth: Dp?,
  onSupportingTextLayout: ((TextLayoutResult) -> Unit)?,
  modifier: Modifier = Modifier,
  headlineModifier: Modifier = Modifier,
) {
  // A caller that measured the row already passes the width down: measuring it here too would open
  // a second subcomposition for the same constraints.
  val content: @Composable (Dp) -> Unit = { width ->
    // The decision depends on the width the texts get, which changes with the row width, the
    // texts themselves and the font scale. Recompute it from a clean state whenever one of those
    // inputs changes so a wider row, a shorter text or a smaller font can restore the inline
    // layout. Within one set of inputs each latch only moves false -> true: flipping back would
    // squeeze the text again and re-break the word on the next layout pass.
    var badgeBelow by
      remember(headline, supporting, width, LocalDensity.current) {
        mutableStateOf(trailing == null)
      }
    var leadingAbove by
      remember(headline, supporting, width, LocalDensity.current) { mutableStateOf(false) }
    val stackedLeading = hasLeading && (stackLeading || leadingAbove)
    val onLayout: ((TextLayoutResult) -> Unit)? =
      if (!badgeBelow) {
        { if (it.breaksWord()) badgeBelow = true }
      } else if (hasLeading && !stackedLeading) {
        { if (it.breaksWord()) leadingAbove = true }
      } else null
    IslandRowContent(
      headline = {
        Text(
          text = headline,
          style = headlineStyle,
          modifier = headlineModifier.islandRowHeadline(),
          onTextLayout = onLayout,
        )
      },
      supportingText =
        if (supporting != null) {
          {
            IslandRowSupportingText(supporting, supportingMaxLines) { layout ->
              onLayout?.invoke(layout)
              onSupportingTextLayout?.invoke(layout)
            }
          }
        } else null,
      supportingContent = supportingContent,
      leading = leading,
      leadingContent = leadingContent,
      trailing = trailing,
      onClick = onClick,
      below = badgeBelow,
      leadingAbove = stackedLeading,
      modifier = modifier,
    )
  }
  if (availableWidth != null) content(availableWidth) else BoxWithConstraints { content(maxWidth) }
}

@Composable
private fun IslandRowSupportingText(
  text: String,
  maxLines: Int,
  onLayout: ((TextLayoutResult) -> Unit)?,
) {
  var overflowing by remember { mutableStateOf(false) }
  Text(
    text = text,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    maxLines = maxLines,
    // One line is clipped by width, not at a word boundary: the fade must land on ink.
    softWrap = maxLines != 1,
    overflow = TextOverflow.Clip,
    onTextLayout = { result ->
      overflowing = result.hasVisualOverflow
      onLayout?.invoke(result)
    },
    modifier =
      Modifier.fadeOverflow(
        overflowing,
        if (maxLines == 1) FadeOverflowOrientation.End else FadeOverflowOrientation.Bottom,
      ),
  )
}

/** Places the row, moving the trailing badge below or stacking the leading anchor above text. */
@Composable
private fun IslandRowContent(
  headline: @Composable () -> Unit,
  supportingText: (@Composable () -> Unit)?,
  supportingContent: (@Composable () -> Unit)?,
  leading: ImageVector?,
  leadingContent: (@Composable () -> Unit)?,
  trailing: (@Composable () -> Unit)?,
  onClick: (() -> Unit)?,
  below: Boolean,
  leadingAbove: Boolean,
  modifier: Modifier = Modifier,
) {
  if (leadingAbove) {
    Column(
      modifier =
        modifier
          .fillMaxWidth()
          .heightIn(min = AppTheme.sizes.touchTarget)
          .then(
            if (onClick != null) Modifier.clickable { onClick() }
            else Modifier.semantics(mergeDescendants = true) {},
          )
          .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.m),
      verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
    ) {
      if (leadingContent != null) {
        leadingContent()
      } else if (leading != null) {
        Icon(
          imageVector = leading,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      headline()
      supportingText?.invoke()
      supportingContent?.invoke()
      trailing?.invoke()
    }
    return
  }
  IslandListItem(
    headline = headline,
    supportingText = if (below) null else supportingText,
    supportingContent =
      if (below) {
        {
          Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
            supportingText?.invoke()
            supportingContent?.invoke()
            trailing?.invoke()
          }
        }
      } else supportingContent,
    leading = leading,
    leadingContent = leadingContent,
    trailing = if (below) null else trailing,
    onClick = onClick,
    modifier = modifier,
  )
}

/** The single list item shared by the plain and the badge-below layouts. */
@Composable
private fun IslandListItem(
  headline: @Composable () -> Unit,
  supportingText: (@Composable () -> Unit)?,
  supportingContent: (@Composable () -> Unit)?,
  leading: ImageVector?,
  leadingContent: (@Composable () -> Unit)?,
  trailing: (@Composable () -> Unit)?,
  onClick: (() -> Unit)?,
  modifier: Modifier = Modifier,
) {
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
    headline()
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
