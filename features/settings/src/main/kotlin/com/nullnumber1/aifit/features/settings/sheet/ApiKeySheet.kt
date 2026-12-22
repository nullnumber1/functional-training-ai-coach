package com.nullnumber1.aifit.features.settings.sheet

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import com.nullnumber1.aifit.core.ui.component.AppModalBottomSheet
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.settings.R

/** AI key edit: a secondary choice, so it opens as a bottom sheet. */
@Composable
fun ApiKeySheet(
  key: String,
  visible: Boolean,
  onKeyChange: (String) -> Unit,
  onToggleVisible: () -> Unit,
  onSave: () -> Unit,
  onClear: (() -> Unit)?,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberApiKeySheetState()
  AppModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    ApiKeySheetContent(key, visible, onKeyChange, onToggleVisible, onSave, onClear)
  }
}

/** The key field and Save stay above the keyboard: no partially expanded sheet. */
@Composable
internal fun rememberApiKeySheetState(): SheetState =
  rememberBottomSheetState(
    initialValue = SheetValue.Hidden,
    enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
  )

/** Sheet body without the modal window, so it can be previewed and captured in screenshots. */
@Composable
internal fun ApiKeySheetContent(
  key: String,
  visible: Boolean,
  onKeyChange: (String) -> Unit,
  onToggleVisible: () -> Unit,
  onSave: () -> Unit,
  onClear: (() -> Unit)?,
) {
  SheetBody(stringResource(R.string.settings_sheet_api_key_title)) {
    // F14 pins PasswordVisualTransformation; M3 1.5 replaces it with a stateful secure field,
    // which would break this stateless sheet. Suppress only this deprecated call.
    @Suppress("DEPRECATION")
    OutlinedTextField(
      value = key,
      onValueChange = onKeyChange,
      label = { Text(stringResource(R.string.settings_sheet_api_key_label)) },
      singleLine = true,
      visualTransformation =
        if (visible) VisualTransformation.None else PasswordVisualTransformation(),
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
      trailingIcon = {
        IconButton(onClick = onToggleVisible) {
          Icon(
            imageVector = visibilityIcon(visible),
            contentDescription =
              stringResource(
                if (visible) R.string.settings_sheet_api_key_hide
                else R.string.settings_sheet_api_key_show,
              ),
          )
        }
      },
      supportingText = { Text(stringResource(R.string.settings_sheet_api_key_stored)) },
      modifier = Modifier.fillMaxWidth(),
    )
    SheetActions {
      if (onClear != null) {
        OutlinedButton(
          onClick = onClear,
          modifier =
            Modifier.heightIn(min = AppTheme.sizes.primaryAction).testTag(SettingsSheetTags.CLEAR),
        ) {
          Text(stringResource(R.string.settings_sheet_clear))
        }
      }
      SaveButton(onSave, enabled = key.isNotBlank())
    }
  }
}

/**
 * Actions of one sheet in equal shares of a row, or on full-width rows as soon as the longest word
 * of any label needs more than its share. A FlowRow compares only the sum of the widths, so it can
 * keep the row and still break a word of the longer label.
 */
@Composable
private fun SheetActions(content: @Composable () -> Unit) {
  Layout(content = content, modifier = Modifier.fillMaxWidth()) { measurables, constraints ->
    val gap = AppTheme.spacing.s.roundToPx()
    val width = constraints.maxWidth
    val share = (width - gap * (measurables.size - 1)) / measurables.size
    val stacked = measurables.any { it.minIntrinsicWidth(Constraints.Infinity) > share }
    val itemWidth = if (stacked) width else share
    val placeables = measurables.map { it.measure(Constraints.fixedWidth(itemWidth)) }
    val height =
      if (stacked) placeables.sumOf { it.height } + gap * (placeables.size - 1)
      else placeables.maxOf { it.height }
    layout(width, height) {
      var x = 0
      var y = 0
      placeables.forEach { placeable ->
        placeable.placeRelative(x, y)
        if (stacked) y += placeable.height + gap else x += placeable.width + gap
      }
    }
  }
}

/**
 * Material visibility glyphs. The project only ships `material-icons-core`, which has no eye icon,
 * so the two standard Material paths are kept here instead of adding a dependency.
 */
@Composable
private fun visibilityIcon(visible: Boolean): ImageVector {
  // Icon re-tints the glyph with LocalContentColor, so the fill only needs to be opaque and is not
  // a remember key: a theme change does not have to rebuild the vector.
  val mask = MaterialTheme.colorScheme.onSurface
  return remember(visible) {
    ImageVector.Builder(
        name = if (visible) "visibility_off" else "visibility",
        defaultWidth = AppTheme.sizes.touchTarget / 2,
        defaultHeight = AppTheme.sizes.touchTarget / 2,
        viewportWidth = ICON_VIEWPORT,
        viewportHeight = ICON_VIEWPORT,
      )
      .addPath(
        pathData =
          PathParser()
            .parsePathString(if (visible) VISIBILITY_OFF_PATH else VISIBILITY_PATH)
            .toNodes(),
        fill = SolidColor(mask),
      )
      .build()
  }
}

private const val ICON_VIEWPORT = 24f

// Kept on one line each: path data has no word boundaries for Android Lint's TextConcatSpace.
private const val VISIBILITY_PATH =
  "M12 4.5C7 4.5 2.73 7.61 1 12c1.73 4.39 6 7.5 11 7.5s9.27-3.11 11-7.5c-1.73-4.39-6-7.5-11-7.5zM12 17c-2.76 0-5-2.24-5-5s2.24-5 5-5 5 2.24 5 5-2.24 5-5 5zm0-8c-1.66 0-3 1.34-3 3s1.34 3 3 3 3-1.34 3-3-1.34-3-3-3z"

private const val VISIBILITY_OFF_PATH =
  "M12 7c2.76 0 5 2.24 5 5 0 .65-.13 1.26-.36 1.83l2.92 2.92c1.51-1.26 2.7-2.89 3.43-4.75-1.73-4.39-6-7.5-11-7.5-1.4 0-2.74.25-3.98.7l2.16 2.16C10.74 7.13 11.35 7 12 7zM2 4.27l2.28 2.28.46.46C3.08 8.3 1.78 10.02 1 12c1.73 4.39 6 7.5 11 7.5 1.55 0 3.03-.3 4.38-.84l.42.42L19.73 22 21 20.73 3.27 3 2 4.27zM7.53 9.8l1.55 1.55c-.05.21-.08.43-.08.65 0 1.66 1.34 3 3 3 .22 0 .44-.03.65-.08l1.55 1.55c-.67.33-1.41.53-2.2.53-2.76 0-5-2.24-5-5 0-.79.2-1.53.53-2.2zm4.31-.78l3.15 3.15.02-.16c0-1.66-1.34-3-3-3l-.17.01z"

@Preview(name = "API key sheet")
@Composable
private fun ApiKeySheetPreview() {
  AppTheme { ApiKeySheet("synthetic-key", false, {}, {}, {}, {}, {}) }
}
