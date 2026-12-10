package com.nullnumber1.aifit.features.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilledTonalToggleButton
import androidx.compose.material3.FilledTonalToggleButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/**
 * The Language row. Unlike the theme row, its labels are sized by their content and flow onto the
 * next line when needed: at a large font scale fixed equal shares would clip the longer localized
 * name. The selected option keeps the shared choice colors, a check icon and radio-button
 * semantics.
 */
@Composable
internal fun LanguageRow(
  selected: AppLocaleUi,
  onSelect: (AppLocaleUi) -> Unit,
  modifier: Modifier = Modifier,
  onLabelLayout: (String, TextLayoutResult) -> Unit = { _, _ -> },
) {
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(
          horizontal = AppTheme.spacing.l,
          vertical = AppTheme.spacing.s,
        ),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
  ) {
    Text(
      text = stringResource(R.string.settings_language),
      style = MaterialTheme.typography.bodyLarge,
    )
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
