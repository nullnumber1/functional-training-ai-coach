package com.nullnumber1.aifit.core.ui.component.island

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.component.ShapedIcon
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/** A whole-row switch: the clickable area covers headline, supporting text and the switch. */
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
  ListItem(
    leadingContent =
      leading?.let { icon -> { ShapedIcon(icon, modifier = Modifier.islandRowAnchor()) } },
    supportingContent =
      if (supporting != null) {
        {
          Text(
            text = supporting,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else null,
    trailingContent = {
      Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    },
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
    )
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
