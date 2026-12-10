package com.nullnumber1.aifit.features.checkin.generation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.component.EmptyState
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.checkin.R

/**
 * Shared F4 error state. Provider, key and catalog problems offer Settings; every other failure
 * offers Retry. A host with an unsaved draft can also offer a way back to that draft.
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
    )
    if (kind.needsSettings) {
      ErrorAction(
        label = stringResource(R.string.today_settings),
        onClick = onOpenSettings,
      )
    } else {
      ErrorAction(
        label = stringResource(R.string.today_retry),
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
private fun ErrorAction(label: String, onClick: () -> Unit) {
  Button(
    onClick = onClick,
    modifier =
      Modifier.padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.m)
        .fillMaxWidth()
        .heightIn(min = AppTheme.sizes.primaryAction),
  ) {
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
