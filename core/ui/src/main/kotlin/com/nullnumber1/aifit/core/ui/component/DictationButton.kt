package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.nullnumber1.aifit.core.ui.R
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/**
 * Shared microphone control for dictation (F11); the touch target is fixed in all states. [enabled]
 * makes an idle control inert without claiming that dictation is running, e.g. while an AI rework
 * owns the field (F6). [DictationButtonState.Busy] is reserved for real speech work.
 */
@Composable
fun DictationButton(
  state: DictationButtonState,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  val description =
    stringResource(
      when (state) {
        DictationButtonState.Idle -> R.string.dictation_button_start
        DictationButtonState.Recording -> R.string.dictation_button_stop
        DictationButtonState.Busy -> R.string.dictation_button_busy
      },
    )
  IconButton(
    onClick = onClick,
    enabled = enabled && state != DictationButtonState.Busy,
    modifier =
      modifier.size(AppTheme.sizes.touchTarget).semantics { contentDescription = description },
  ) {
    when (state) {
      DictationButtonState.Idle ->
        Icon(
          imageVector = AppIcons.Mic,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      DictationButtonState.Recording ->
        Icon(
          imageVector = AppIcons.Stop,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.error,
        )
      DictationButtonState.Busy -> LoadingIndicator(modifier = Modifier.size(IconSize))
    }
  }
}

private val IconSize = 24.dp

@Preview
@Composable
private fun DictationButtonStatesPreview() {
  AppTheme {
    Surface {
      Row(horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.m)) {
        DictationButton(DictationButtonState.Idle, onClick = {})
        DictationButton(DictationButtonState.Recording, onClick = {})
        DictationButton(DictationButtonState.Busy, onClick = {})
        DictationButton(DictationButtonState.Idle, onClick = {}, enabled = false)
      }
    }
  }
}
