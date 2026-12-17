package com.nullnumber1.aifit.core.ui.component.island

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.component.FadeOverflowOrientation
import com.nullnumber1.aifit.core.ui.component.fadeOverflow
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/**
 * Settings row with a transparent container: the island supplies the surface and the shape.
 * [supportingMaxLines] clips long free text (a seed, a URL) with a fade, never an ellipsis.
 *
 * With [avoidCrowdedTrailing], a trailing badge that would split a word in the headline or in the
 * supporting text moves below it and lets the text take the full row width. The decision comes from
 * the text's own layout; a badge that leaves every word whole keeps its place at the end of the
 * row. The decision is recomputed when either text, the row width or the font scale changes. Only
 * rows that opt in measure their width through subcomposition; the rest lay out directly.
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
) {
  var supportingOverflowing by remember { mutableStateOf(false) }
  val supportingText: (@Composable (((TextLayoutResult) -> Unit)?) -> Unit)? =
    if (supporting != null) {
      { onLayout ->
        Text(
          text = supporting,
          style =
            MaterialTheme.typography.bodyMedium.copy(
              lineBreak = LineBreak.Paragraph,
              hyphens = Hyphens.Auto,
            ),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = supportingMaxLines,
          // One line is clipped by width, not at a word boundary: the fade must land on ink.
          softWrap = supportingMaxLines != 1,
          overflow = TextOverflow.Clip,
          onTextLayout = { result ->
            supportingOverflowing = result.hasVisualOverflow
            onLayout?.invoke(result)
          },
          modifier =
            Modifier.fadeOverflow(
              supportingOverflowing,
              if (supportingMaxLines == 1) FadeOverflowOrientation.End
              else FadeOverflowOrientation.Bottom,
            ),
        )
      }
    } else null
  // Only rows that can move a trailing badge need the available width. BoxWithConstraints is a
  // SubcomposeLayout: wrapping every row costs an extra subcomposition and makes intrinsic
  // measurement (e.g. Modifier.height(IntrinsicSize.Min)) throw for callers that need it.
  if (avoidCrowdedTrailing && trailing != null) {
    BoxWithConstraints {
      // The decision depends on the width the texts get, which changes with the row width, the
      // texts themselves and the font scale. Recompute it from a clean state whenever one of those
      // inputs changes so a wider row, a shorter text or a smaller font can restore the trailing
      // badge. Within one set of inputs the latch only moves false -> true: flipping back would put
      // the badge beside the text again and re-break the word on the next layout pass.
      var badgeBelow by
        remember(headline, supporting, maxWidth, LocalDensity.current) {
          mutableStateOf(false)
        }
      val onHeadlineLayout: ((TextLayoutResult) -> Unit)? =
        if (!badgeBelow) {
          { if (it.breaksWord(headline)) badgeBelow = true }
        } else null
      val onSupportingLayout: ((TextLayoutResult) -> Unit)? =
        if (!badgeBelow && supporting != null) {
          { if (it.breaksWord(supporting)) badgeBelow = true }
        } else null
      IslandRowContent(
        headline = {
          Text(
            text = headline,
            style =
              headlineStyle.copy(
                lineBreak = LineBreak.Paragraph,
                hyphens = Hyphens.Auto,
              ),
            modifier = headlineModifier.islandRowHeadline(),
            onTextLayout = onHeadlineLayout,
          )
        },
        supportingText = supportingText?.let { content -> { content(onSupportingLayout) } },
        supportingContent = supportingContent,
        leading = leading,
        leadingContent = leadingContent,
        trailing = trailing,
        onClick = onClick,
        below = badgeBelow,
        modifier = modifier,
      )
    }
  } else {
    IslandRowContent(
      headline = {
        Text(
          text = headline,
          style =
            headlineStyle.copy(
              lineBreak = LineBreak.Paragraph,
              hyphens = Hyphens.Auto,
            ),
          modifier = headlineModifier.islandRowHeadline(),
        )
      },
      supportingText = supportingText?.let { content -> { content(null) } },
      supportingContent = supportingContent,
      leading = leading,
      leadingContent = leadingContent,
      trailing = trailing,
      onClick = onClick,
      below = false,
      modifier = modifier,
    )
  }
}

/** Places the row, moving the trailing badge below the text when [below] is set. */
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
  modifier: Modifier = Modifier,
) {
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

/** A line ending inside a word means a trailing badge needs the width it currently takes. */
private fun TextLayoutResult.breaksWord(text: String): Boolean =
  (0 until lineCount).any { line ->
    val end = getLineEnd(line, visibleEnd = true)
    end < text.length && !text[end].isWhitespace() && (end == 0 || text[end - 1] != '-')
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
