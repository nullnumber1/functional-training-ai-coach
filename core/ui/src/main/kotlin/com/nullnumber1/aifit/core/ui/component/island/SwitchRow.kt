package com.nullnumber1.aifit.core.ui.component.island

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.component.ShapedIcon
import com.nullnumber1.aifit.core.ui.component.breaksWord
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/**
 * A whole-row switch: the clickable area covers headline, supporting text and the switch. When a
 * narrow row at a large font scale would split a word in the headline or supporting text, the
 * switch first moves below the text and, if a leading anchor still crowds the word, both chrome
 * controls stack into a header row above full-width text.
 */
@Composable
fun SwitchRow(
  headline: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
  supporting: String? = null,
  enabled: Boolean = true,
  leading: ImageVector? = null,
) {
  val rowModifier =
    modifier
      .heightIn(min = AppTheme.sizes.touchTarget)
      .toggleable(
        value = checked,
        enabled = enabled,
        role = Role.Switch,
        onValueChange = onCheckedChange,
      )
  BoxWithConstraints {
    // Recompute from the inline layout whenever the text, anchor, width or font scale changes.
    // Within one set of inputs the layout only relaxes (Inline -> SwitchBelow -> Stacked), so it
    // never oscillates back into a crowded row that re-breaks the word.
    var layout by
      remember(headline, supporting, leading, maxWidth, LocalDensity.current) {
        mutableStateOf(SwitchRowLayout.Inline)
      }
    val nextLayout = layout.next(hasLeading = leading != null)
    val onHeadlineLayout: ((TextLayoutResult) -> Unit)? = nextLayout?.let { next ->
      { if (it.breaksWord()) layout = next }
    }
    val onSupportingLayout: ((TextLayoutResult) -> Unit)? =
      if (supporting != null && nextLayout != null) {
        { if (it.breaksWord()) layout = nextLayout }
      } else null
    if (layout == SwitchRowLayout.Stacked && leading != null) {
      StackedSwitchRow(
        headline = headline,
        supporting = supporting,
        leading = leading,
        checked = checked,
        enabled = enabled,
        modifier = rowModifier,
      )
    } else {
      ListItemSwitchRow(
        headline = headline,
        supporting = supporting,
        leading = leading,
        checked = checked,
        enabled = enabled,
        switchBelow = layout == SwitchRowLayout.SwitchBelow,
        onHeadlineLayout = onHeadlineLayout,
        onSupportingLayout = onSupportingLayout,
        modifier = rowModifier,
      )
    }
  }
}

private enum class SwitchRowLayout {
  Inline,
  SwitchBelow,
  Stacked,
}

/** The next, more relaxed layout after a word broke in this one; null when none is left. */
private fun SwitchRowLayout.next(hasLeading: Boolean): SwitchRowLayout? =
  when {
    this == SwitchRowLayout.Inline -> SwitchRowLayout.SwitchBelow
    this == SwitchRowLayout.SwitchBelow && hasLeading -> SwitchRowLayout.Stacked
    else -> null
  }

@Composable
private fun ListItemSwitchRow(
  headline: String,
  supporting: String?,
  leading: ImageVector?,
  checked: Boolean,
  enabled: Boolean,
  switchBelow: Boolean,
  onHeadlineLayout: ((TextLayoutResult) -> Unit)?,
  onSupportingLayout: ((TextLayoutResult) -> Unit)?,
  modifier: Modifier = Modifier,
) {
  val supportingText: (@Composable () -> Unit)? =
    if (supporting != null) {
      {
        Text(
          text = supporting,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          onTextLayout = onSupportingLayout,
        )
      }
    } else null
  ListItem(
    leadingContent =
      leading?.let { icon -> { ShapedIcon(icon, modifier = Modifier.islandRowAnchor()) } },
    supportingContent =
      if (switchBelow) {
        {
          Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
            supportingText?.invoke()
            Switch(checked = checked, onCheckedChange = null, enabled = enabled)
          }
        }
      } else supportingText,
    trailingContent =
      if (switchBelow) null
      else {
        { Switch(checked = checked, onCheckedChange = null, enabled = enabled) }
      },
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    modifier = modifier,
  ) {
    Text(
      text = headline,
      style = MaterialTheme.typography.bodyLarge,
      modifier = Modifier.islandRowHeadline(),
      onTextLayout = onHeadlineLayout,
    )
  }
}

@Composable
private fun StackedSwitchRow(
  headline: String,
  supporting: String?,
  leading: ImageVector,
  checked: Boolean,
  enabled: Boolean,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.m),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      ShapedIcon(leading, modifier = Modifier.islandRowAnchor())
      Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
    Text(
      text = headline,
      style = MaterialTheme.typography.bodyLarge,
      modifier = Modifier.islandRowHeadline(),
    )
    if (supporting != null) {
      Text(
        text = supporting,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Preview(name = "Switch row variants")
@Composable
private fun SwitchRowPreview() {
  AppTheme {
    Surface {
      Column {
        SwitchRow(headline = "Dynamic color", checked = true, onCheckedChange = {})
        SwitchRow(
          headline = "Pure black",
          supporting = "Dark theme only",
          checked = false,
          onCheckedChange = {},
          enabled = false,
          leading = Icons.Default.Settings,
        )
      }
    }
  }
}
