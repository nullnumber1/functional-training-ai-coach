package com.nullnumber1.aifit.features.settings

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings

/**
 * Destructive-import confirmation. A null [selectedUri] means no selection is pending, so nothing
 * is shown. The selected file is only read after [onConfirm]; every other exit, including back and
 * a tap outside, calls [onDismiss] and leaves the data untouched. Cancel keeps the TextButton's
 * default `primary` content; Replace uses `error`. ImportReplaceButtonContrastTest checks both
 * roles against the dialog surface and against each other in light and dark Classic palettes.
 */
@Composable
internal fun ImportReplaceDialog(
  selectedUri: String?,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  if (selectedUri == null) return
  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = modifier.testTag(ImportReplaceTags.DIALOG),
    icon = { Icon(Icons.Filled.Warning, contentDescription = null) },
    title = {
      Text(
        text = stringResource(R.string.settings_import_replace_title),
        modifier = Modifier.testTag(ImportReplaceTags.TITLE),
      )
    },
    text = {
      Text(
        text = stringResource(R.string.settings_import_replace_body),
        modifier = Modifier.testTag(ImportReplaceTags.TEXT),
      )
    },
    confirmButton = {
      TextButton(
        onClick = onConfirm,
        modifier =
          Modifier.heightIn(min = AppTheme.sizes.touchTarget).testTag(ImportReplaceTags.CONFIRM),
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
      ) {
        Text(stringResource(R.string.settings_import_replace_confirm))
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier =
          Modifier.heightIn(min = AppTheme.sizes.touchTarget).testTag(ImportReplaceTags.DISMISS),
      ) {
        Text(stringResource(R.string.settings_import_replace_dismiss))
      }
    },
  )
}

/** Test tags for the confirmation parts that are checked at double font scale. */
internal object ImportReplaceTags {
  const val DIALOG = "settings-import-replace-dialog"
  const val TITLE = "settings-import-replace-title"
  const val TEXT = "settings-import-replace-text"
  const val CONFIRM = "settings-import-replace-confirm"
  const val DISMISS = "settings-import-replace-dismiss"
}

@Preview(name = "Import replace confirmation, light")
@Composable
private fun ImportReplaceDialogLightPreview() =
  AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
    ImportReplaceDialog(PREVIEW_URI, {}, {})
  }

@Preview(name = "Import replace confirmation, dark")
@Composable
private fun ImportReplaceDialogDarkPreview() =
  AppTheme(ThemeSettings(mode = ThemeMode.Dark)) {
    ImportReplaceDialog(PREVIEW_URI, {}, {})
  }

private const val PREVIEW_URI = "content://synthetic/backup"
