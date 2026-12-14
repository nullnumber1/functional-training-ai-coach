package com.nullnumber1.aifit.core.ui.permission

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.R
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Presentation of one dictation message, including what its action does. */
data class DictationSnackbar(
  val message: String,
  val actionLabel: String?,
  val duration: SnackbarDuration,
  val onAction: () -> Unit,
)

/**
 * A permanent microphone denial gets [openSettingsText] and stays until dismissed or used; a first
 * denial keeps the short message, and a failed download keeps its retry action.
 */
fun dictationSnackbar(
  message: String,
  isPermanent: Boolean,
  isDownloadFailed: Boolean,
  openSettingsText: String,
  retryText: String? = null,
  canRetry: Boolean = true,
  onRetry: () -> Unit = {},
  onOpenSettings: () -> Unit,
): DictationSnackbar =
  when {
    isPermanent ->
      DictationSnackbar(message, openSettingsText, SnackbarDuration.Indefinite, onOpenSettings)
    isDownloadFailed && canRetry && retryText != null ->
      DictationSnackbar(message, retryText, SnackbarDuration.Long, onRetry)
    else -> DictationSnackbar(message, null, SnackbarDuration.Short) {}
  }

/**
 * Shows one-shot dictation messages. Screens keep their own message enums and only describe each
 * message; the snackbar behaviour stays in one place.
 */
@Composable
fun <T> DictationMessagesEffect(
  messages: Flow<T>,
  hostState: SnackbarHostState,
  describe: (T) -> DictationSnackbar,
) {
  val currentDescribe by rememberUpdatedState(describe)
  LaunchedEffect(messages) {
    messages.collect { message ->
      val snack = currentDescribe(message)
      val result =
        hostState.showSnackbar(
          message = snack.message,
          actionLabel = snack.actionLabel,
          duration = snack.duration,
        )
      if (result == SnackbarResult.ActionPerformed) snack.onAction()
    }
  }
}

@Preview(name = "Dictation messages effect")
@Composable
private fun DictationMessagesEffectPreview() {
  AppTheme {
    Surface(modifier = Modifier.fillMaxWidth()) {
      val openSettingsText = stringResource(R.string.dictation_open_settings)
      val hostState = remember { SnackbarHostState() }
      DictationMessagesEffect(flowOf("No microphone access"), hostState) { message ->
        dictationSnackbar(
          message = message,
          isPermanent = true,
          isDownloadFailed = false,
          openSettingsText = openSettingsText,
          onOpenSettings = {},
        )
      }
      SnackbarHost(hostState)
    }
  }
}
