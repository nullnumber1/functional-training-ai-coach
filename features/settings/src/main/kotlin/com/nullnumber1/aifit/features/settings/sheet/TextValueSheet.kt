package com.nullnumber1.aifit.features.settings.sheet

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.component.AppModalBottomSheet
import com.nullnumber1.aifit.core.ui.component.ButtonIconLabel
import com.nullnumber1.aifit.core.ui.component.FormColumn
import com.nullnumber1.aifit.core.ui.component.NamedTextField
import com.nullnumber1.aifit.core.ui.modifier.sheetBottomInset
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.settings.R

/** Free-text setting (base URL, model): a secondary choice, so it opens as a bottom sheet. */
@Composable
fun TextValueSheet(
  title: String,
  value: String,
  onValueChange: (String) -> Unit,
  onSave: () -> Unit,
  onDismiss: () -> Unit,
  keyboardType: KeyboardType = KeyboardType.Text,
  error: String? = null,
) {
  val sheetState = rememberTextValueSheetState()
  AppModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    TextValueSheetContent(title, value, onValueChange, onSave, keyboardType, error)
  }
}

/** The field and Save stay above the keyboard: no partially expanded sheet. */
@Composable
internal fun rememberTextValueSheetState(): SheetState =
  rememberBottomSheetState(
    initialValue = SheetValue.Hidden,
    enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
  )

/** Sheet body without the modal window, so it can be previewed and captured in screenshots. */
@Composable
internal fun TextValueSheetContent(
  title: String,
  value: String,
  onValueChange: (String) -> Unit,
  onSave: () -> Unit,
  keyboardType: KeyboardType = KeyboardType.Text,
  error: String? = null,
) {
  SheetBody(title) {
    NamedTextField(title) { name ->
      OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        trailingIcon = name,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
    }
    SaveButton(onSave, Modifier.fillMaxWidth(), value.isNotBlank())
  }
}

/**
 * Shared heading, spacing and scrolling for every settings sheet body. [modifier] stands directly
 * after the scroll of [scrollState], so it applies to the scrolled content.
 */
@Composable
internal fun SheetBody(
  title: String,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
  scrollState: ScrollState = rememberScrollState(),
  content: @Composable ColumnScope.() -> Unit,
) {
  FormColumn(
    modifier =
      Modifier.fillMaxWidth()
        .imePadding()
        .verticalScroll(scrollState)
        .then(modifier)
        .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.m)
        .sheetBottomInset(),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
  ) {
    // A subtitle names the context of the sheet (for example the place of a picker) and stays
    // attached to the title instead of taking the full section spacing.
    Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
      Text(text = title, style = MaterialTheme.typography.headlineSmall)
      if (subtitle != null) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    content()
  }
}

/** Shared primary action; the save button keeps the full width unless a sibling shares the row. */
@Composable
internal fun SaveButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  Button(
    onClick = onClick,
    modifier =
      modifier.heightIn(min = AppTheme.sizes.primaryAction).testTag(SettingsSheetTags.SAVE),
    enabled = enabled,
  ) {
    ButtonIconLabel(
      icon = Icons.Default.Check,
      label = stringResource(R.string.settings_sheet_save),
      iconModifier = Modifier.testTag(SettingsSheetTags.SAVE_ICON),
    )
  }
}

/** Tags of the shared sheet buttons, used by the layout audit at large font scales. */
internal object SettingsSheetTags {
  const val CLEAR = "settings-api-key-clear"
  const val SAVE = "settings-save-button"
  const val SAVE_ICON = "settings-save-icon"
}

@Preview(name = "Text value sheet")
@Composable
private fun TextValueSheetPreview() {
  AppTheme { TextValueSheet("Model", "gpt-4o-mini", {}, {}, {}) }
}
