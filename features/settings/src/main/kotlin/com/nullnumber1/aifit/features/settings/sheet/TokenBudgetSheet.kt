package com.nullnumber1.aifit.features.settings.sheet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.component.AppIcons
import com.nullnumber1.aifit.core.ui.component.AppModalBottomSheet
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.settings.R
import java.text.NumberFormat

/** Context token budget edit: a secondary choice, so it opens as a bottom sheet. */
@Composable
fun TokenBudgetSheet(
  value: Int,
  onValueChange: (Int) -> Unit,
  onSave: () -> Unit,
  onDismiss: () -> Unit,
) {
  AppModalBottomSheet(onDismissRequest = onDismiss) {
    TokenBudgetSheetContent(value, onValueChange, onSave)
  }
}

/** Sheet body without the modal window, so it can be previewed and captured in screenshots. */
@Composable
internal fun TokenBudgetSheetContent(value: Int, onValueChange: (Int) -> Unit, onSave: () -> Unit) {
  SheetBody(stringResource(R.string.settings_sheet_token_budget_title)) {
    val label = stringResource(R.string.settings_sheet_token_budget)
    val decrease = stringResource(R.string.settings_sheet_decrease, label)
    val increase = stringResource(R.string.settings_sheet_increase, label)
    val locale = LocalConfiguration.current.locales[0]
    val number = remember(value, locale) { NumberFormat.getIntegerInstance(locale).format(value) }
    // The sheet title already names the setting, so the stepper row carries no side label: at
    // fontScale 2 a weighted label would be squeezed and hyphenated next to "200,000".
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement =
        Arrangement.spacedBy(AppTheme.spacing.xs, Alignment.CenterHorizontally),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(
        onClick = { onValueChange(stepBudget(value, -1)) },
        modifier =
          Modifier.size(AppTheme.sizes.touchTarget).semantics { contentDescription = decrease },
      ) {
        Icon(AppIcons.Remove, contentDescription = null)
      }
      Row(
        modifier = Modifier.weight(1f, fill = false),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
      ) {
        Text(text = number, style = AppTheme.numerals.metric, maxLines = 1)
        Text(
          text = pluralStringResource(R.plurals.settings_sheet_tokens, value),
          style = MaterialTheme.typography.labelMedium,
        )
      }
      IconButton(
        onClick = { onValueChange(stepBudget(value, 1)) },
        modifier =
          Modifier.size(AppTheme.sizes.touchTarget).semantics { contentDescription = increase },
      ) {
        Icon(Icons.Default.Add, contentDescription = null)
      }
    }
    Text(
      text = stringResource(R.string.settings_sheet_token_budget_hint),
      style = MaterialTheme.typography.bodySmall,
    )
    SaveButton(onSave, Modifier.fillMaxWidth())
  }
}

@Preview(name = "Token budget sheet")
@Composable
private fun TokenBudgetSheetPreview() {
  AppTheme { TokenBudgetSheet(16_000, {}, {}, {}) }
}
