package com.nullnumber1.aifit.core.ui.component.island

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.component.ShapedIcon
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/**
 * A whole-row switch: the clickable area covers headline, supporting text and the switch. When a
 * localized word would break beside the switch, the switch moves below the text and the text takes
 * the full row width. The decision is recomputed when either text, the width or the font scale
 * changes, so a wider row restores the switch at the end.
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
  BoxWithConstraints {
    var switchBelow by
      remember(headline, supporting, maxWidth, LocalDensity.current) { mutableStateOf(false) }
    val onHeadlineLayout: ((TextLayoutResult) -> Unit)? =
      if (!switchBelow) {
        { if (it.breaksWord(headline)) switchBelow = true }
      } else null
    val onSupportingLayout: ((TextLayoutResult) -> Unit)? =
      if (!switchBelow && supporting != null) {
        { if (it.breaksWord(supporting)) switchBelow = true }
      } else null
    val switch: @Composable () -> Unit = {
      Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
    ListItem(
      leadingContent =
        leading?.let { icon -> { ShapedIcon(icon, modifier = Modifier.islandRowAnchor()) } },
      supportingContent =
        if (supporting != null || switchBelow) {
          {
            Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
              if (supporting != null) {
                Text(
                  text = supporting,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  onTextLayout = onSupportingLayout,
                )
              }
              if (switchBelow) switch()
            }
          }
        } else null,
      trailingContent = if (switchBelow) null else switch,
      colors = ListItemDefaults.colors(containerColor = Color.Transparent),
      modifier =
        modifier
          .heightIn(min = AppTheme.sizes.touchTarget)
          .toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Switch,
            onValueChange = onCheckedChange,
          ),
    ) {
      Text(
        text = headline,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.islandRowHeadline(),
        onTextLayout = onHeadlineLayout,
      )
    }
  }
}

/** A line ending inside a word means the switch needs the width it currently takes. */
private fun TextLayoutResult.breaksWord(text: String): Boolean =
  (0 until lineCount).any { line ->
    val end = getLineEnd(line, visibleEnd = true)
    end < text.length && !text[end].isWhitespace() && (end == 0 || text[end - 1] != '-')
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
