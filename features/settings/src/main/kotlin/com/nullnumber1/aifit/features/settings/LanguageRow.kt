package com.nullnumber1.aifit.features.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.component.ShapedIcon
import com.nullnumber1.aifit.core.ui.component.island.islandRowAnchor
import com.nullnumber1.aifit.core.ui.component.island.islandRowHeadline
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/**
 * The Language row. Its labels are sized by their content and flow onto the next line when needed:
 * at a large font scale fixed equal shares would clip the longer localized name. The selected
 * option keeps the shared choice colors, a check icon and radio-button semantics. The headline and
 * the buttons share one `ListItem`, so the buttons start at the headline's x, after the anchor.
 */
@Composable
internal fun LanguageRow(
  selected: AppLocaleUi,
  onSelect: (AppLocaleUi) -> Unit,
  modifier: Modifier = Modifier,
  leading: ImageVector = Icons.AutoMirrored.Filled.List,
  onLabelLayout: (String, TextLayoutResult) -> Unit = { _, _ -> },
) {
  ListItem(
    leadingContent = { ShapedIcon(leading, modifier = Modifier.islandRowAnchor()) },
    supportingContent = {
      FlowRow(
        modifier = Modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
        verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
      ) {
        AppLocaleUi.entries.forEach { option ->
          val label = stringResource(option.labelRes())
          val checked = option == selected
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
            contentPadding = PaddingValues(horizontal = AppTheme.spacing.s),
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
            Text(
              text = label,
              style = MaterialTheme.typography.labelLarge,
              onTextLayout = { onLabelLayout(label, it) },
            )
          }
        }
      }
    },
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    contentPadding = PaddingValues(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.s),
    modifier = modifier,
  ) {
    Text(
      text = stringResource(R.string.settings_language),
      style = MaterialTheme.typography.bodyLarge,
      modifier = Modifier.islandRowHeadline(),
    )
  }
}

/** English and Русский are their own names in every locale. */
internal fun AppLocaleUi.labelRes(): Int =
  when (this) {
    AppLocaleUi.System -> R.string.settings_locale_system
    AppLocaleUi.English -> R.string.settings_locale_english
    AppLocaleUi.Russian -> R.string.settings_locale_russian
  }

@Preview(name = "Language row, Russian")
@Composable
private fun LanguageRowPreview() {
  AppTheme { Surface { LanguageRow(AppLocaleUi.Russian, {}) } }
}
