package com.nullnumber1.aifit.core.ui.component.island

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.FilledTonalToggleButton
import androidx.compose.material3.FilledTonalToggleButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.component.ShapedIcon
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings

/**
 * Island row for a single choice whose buttons sit below the headline. The leading anchor, the
 * headline and the buttons share one `ListItem`, so the buttons start at the headline's x, never at
 * the island edge. Buttons are content sized and wrap as whole units: an anchored row is narrower
 * than [ChoiceRow], and a connected group would split a long localized label inside a word at a
 * large font scale. Selection, colors and radio-button semantics match the shared choice controls.
 */
@Composable
fun <T> IslandChoiceRow(
  leading: ImageVector,
  headline: String,
  options: List<T>,
  selected: T?,
  optionLabel: @Composable (T) -> String,
  onSelect: (T) -> Unit,
  modifier: Modifier = Modifier,
) {
  ListItem(
    leadingContent = { ShapedIcon(leading, modifier = Modifier.islandRowAnchor()) },
    supportingContent = {
      FlowRow(
        modifier = Modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
        verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
      ) {
        options.forEach { option ->
          val checked = selected == option
          FilledTonalToggleButton(
            checked = checked,
            onCheckedChange = { if (it) onSelect(option) },
            colors =
              FilledTonalToggleButtonDefaults.colors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurface,
                checkedContainerColor = MaterialTheme.colorScheme.primary,
                checkedContentColor = MaterialTheme.colorScheme.onPrimary,
              ),
            contentPadding =
              PaddingValues(
                horizontal = AppTheme.spacing.s,
                vertical = AppTheme.spacing.xxs,
              ),
            modifier =
              Modifier.heightIn(min = AppTheme.sizes.touchTarget).semantics {
                role = Role.RadioButton
                this@semantics.selected = checked
              },
          ) {
            if (checked) {
              Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                modifier = Modifier.size(AppTheme.sizes.choiceCheck),
              )
              Spacer(Modifier.width(AppTheme.spacing.xxs))
            }
            Text(text = optionLabel(option), style = MaterialTheme.typography.labelLarge)
          }
        }
      }
    },
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    contentPadding = PaddingValues(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.xs),
    modifier = modifier.heightIn(min = AppTheme.sizes.touchTarget),
  ) {
    Text(
      text = headline,
      style = MaterialTheme.typography.bodyLarge,
      modifier = Modifier.islandRowHeadline(),
    )
  }
}

@Preview(name = "Island choice row, anchored, light")
@Composable
private fun IslandChoiceRowLightPreview() {
  AppTheme {
    Surface {
      IslandChoiceRow(
        leading = Icons.Default.DateRange,
        headline = "Training frequency",
        options = listOf(1, 2, 3),
        selected = 2,
        optionLabel = { "$it per week" },
        onSelect = {},
      )
    }
  }
}

@Preview(name = "Island choice row, anchored, dark")
@Composable
private fun IslandChoiceRowDarkPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Dark)) {
    Surface {
      IslandChoiceRow(
        leading = Icons.Default.DateRange,
        headline = "Training frequency",
        options = listOf(1, 2, 3),
        selected = 2,
        optionLabel = { "$it per week" },
        onSelect = {},
      )
    }
  }
}
