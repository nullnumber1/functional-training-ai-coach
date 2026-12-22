package com.nullnumber1.aifit.features.checkin.generation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.component.EmptyState
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.checkin.R

/**
 * Shared F4 error state. Provider, key and catalog problems offer Settings; every other failure
 * offers Retry. A host can add a secondary action that leaves the error: back to an unsaved draft
 * or to its normal state.
 */
@Composable
fun GenerationError(
  kind: GenerationErrorKind,
  onRetry: () -> Unit,
  onOpenSettings: () -> Unit,
  modifier: Modifier = Modifier,
  secondaryLabel: String? = null,
  onSecondaryAction: (() -> Unit)? = null,
) {
  Column(modifier = modifier.fillMaxWidth()) {
    EmptyState(
      title = stringResource(R.string.today_error_title),
      body = stringResource(kind.bodyRes()),
      modifier = Modifier.weight(1f),
      icon = Icons.Default.Warning,
      // The reason has to stay visible above two actions in a low window.
      titleStyle = MaterialTheme.typography.headlineSmall,
    )
    if (kind.needsSettings) {
      ErrorAction(
        label = stringResource(R.string.today_settings),
        icon = Icons.Default.Settings,
        onClick = onOpenSettings,
      )
    } else {
      ErrorAction(
        label = stringResource(R.string.today_retry),
        icon = Icons.Default.Refresh,
        onClick = onRetry,
      )
    }
    if (secondaryLabel != null && onSecondaryAction != null) {
      TextButton(
        onClick = onSecondaryAction,
        modifier =
          Modifier.padding(horizontal = AppTheme.spacing.l)
            .padding(bottom = AppTheme.spacing.m)
            .fillMaxWidth()
            .heightIn(min = AppTheme.sizes.touchTarget),
      ) {
        Text(text = secondaryLabel)
      }
    }
  }
}

@Composable
private fun ErrorAction(label: String, icon: ImageVector, onClick: () -> Unit) {
  Button(
    onClick = onClick,
    modifier =
      Modifier.padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.m)
        .fillMaxWidth()
        .heightIn(min = AppTheme.sizes.primaryAction),
  ) {
    Icon(icon, contentDescription = null)
    Spacer(Modifier.width(AppTheme.spacing.s))
    Text(text = label, style = MaterialTheme.typography.titleMedium)
  }
}

@Preview
@Composable
private fun GenerationErrorPreview() {
  AppTheme {
    Surface {
      GenerationError(
        kind = GenerationErrorKind.Offline,
        onRetry = {},
        onOpenSettings = {},
      )
    }
  }
}

@Preview
@Composable
private fun GenerationErrorWithSecondaryActionPreview() {
  AppTheme {
    Surface {
      GenerationError(
        kind = GenerationErrorKind.RateLimited,
        onRetry = {},
        onOpenSettings = {},
        secondaryLabel = stringResource(R.string.checkin_edit_form),
        onSecondaryAction = {},
      )
    }
  }
}
