package com.nullnumber1.aifit.features.settings.sheet

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.model.FREE_TEXT_MAX_LENGTH
import com.nullnumber1.aifit.core.ui.R as CoreUiR
import com.nullnumber1.aifit.core.ui.component.AppModalBottomSheet
import com.nullnumber1.aifit.core.ui.component.DictationButton
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.component.SpeechModelWaitingText
import com.nullnumber1.aifit.core.ui.component.rememberLimitedInput
import com.nullnumber1.aifit.core.ui.permission.DictationMessagesEffect
import com.nullnumber1.aifit.core.ui.permission.dictationSnackbar
import com.nullnumber1.aifit.core.ui.permission.openAppSettings
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.settings.R
import com.nullnumber1.aifit.features.settings.vm.SettingsDictationMessage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOf

/** Seed edit: a secondary choice, so it opens as a bottom sheet. */
@Composable
fun SeedSheet(
  value: String,
  onValueChange: (String) -> Unit,
  onSave: () -> Unit,
  onDismiss: () -> Unit,
  onDictate: () -> Unit = {},
  dictationButton: DictationButtonState? = null,
  modelDownloadMb: Pair<Int, Int>? = null,
  messages: Flow<SettingsDictationMessage?> = flowOf(null),
  canRetryDownload: Boolean = false,
  onDictationRetry: () -> Unit = {},
  modelWaiting: Boolean = false,
) {
  // The new sheet state has no skipPartiallyExpanded flag: omitting PartiallyExpanded is the same.
  val sheetState =
    rememberBottomSheetState(
      initialValue = SheetValue.Hidden,
      enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
  AppModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    SeedSheetContent(
      value,
      onValueChange,
      onSave,
      onDictate,
      dictationButton,
      modelDownloadMb,
      messages,
      canRetryDownload,
      onDictationRetry,
      modelWaiting,
    )
  }
}

/** Sheet body without the modal window, so it can be previewed and captured in screenshots. */
@Composable
internal fun SeedSheetContent(
  value: String,
  onValueChange: (String) -> Unit,
  onSave: () -> Unit,
  onDictate: () -> Unit = {},
  dictationButton: DictationButtonState? = null,
  modelDownloadMb: Pair<Int, Int>? = null,
  messages: Flow<SettingsDictationMessage?> = flowOf(null),
  canRetryDownload: Boolean = false,
  onDictationRetry: () -> Unit = {},
  modelWaiting: Boolean = false,
) {
  // The sheet occupies its own dialog window, so dictation messages must be hosted here: a
  // snackbar in the Route window sits under the scrim and its Retry action is not reachable.
  val snackbarHostState = remember { SnackbarHostState() }
  val context = LocalContext.current
  val microphoneText = stringResource(R.string.settings_sheet_dictation_no_microphone)
  val noSpeechText = stringResource(R.string.settings_sheet_dictation_no_speech)
  val recognitionText = stringResource(R.string.settings_sheet_dictation_recognition_failed)
  val downloadFailedText = stringResource(R.string.settings_sheet_dictation_download_failed)
  val retryText = stringResource(R.string.settings_sheet_dictation_retry)
  val openSettingsText = stringResource(CoreUiR.string.dictation_open_settings)
  val messageTexts =
    mapOf(
      SettingsDictationMessage.Microphone to microphoneText,
      SettingsDictationMessage.MicrophonePermanentlyDenied to microphoneText,
      SettingsDictationMessage.NoSpeech to noSpeechText,
      SettingsDictationMessage.RecognitionFailed to recognitionText,
      SettingsDictationMessage.ModelDownloadFailed to downloadFailedText,
    )
  val presentMessages = remember(messages) { messages.filterNotNull() }
  DictationMessagesEffect(presentMessages, snackbarHostState) { message ->
    dictationSnackbar(
      message = messageTexts.getValue(message),
      isPermanent = message == SettingsDictationMessage.MicrophonePermanentlyDenied,
      isDownloadFailed = message == SettingsDictationMessage.ModelDownloadFailed,
      openSettingsText = openSettingsText,
      retryText = retryText,
      canRetry = canRetryDownload,
      onRetry = onDictationRetry,
      onOpenSettings = context::openAppSettings,
    )
  }
  // The host is a sibling below the body: a snackbar takes its own height and lifts the Save
  // button instead of covering it. Empty hosts measure to zero.
  Column(Modifier.fillMaxWidth()) {
    Column(
      Modifier.fillMaxWidth()
        .then(
          if (snackbarHostState.currentSnackbarData != null) {
            Modifier.consumeWindowInsets(WindowInsets.ime)
          } else {
            Modifier
          },
        ),
    ) {
      SheetBody(stringResource(R.string.settings_sheet_seed_title)) {
        val input = rememberLimitedInput(value, FREE_TEXT_MAX_LENGTH, onValueChange)
        OutlinedTextField(
          value = input.value,
          onValueChange = input.onValueChange,
          label = { Text(stringResource(R.string.settings_sheet_seed_label)) },
          trailingIcon =
            dictationButton?.let { state ->
              { DictationButton(state = state, onClick = onDictate) }
            },
          supportingText = {
            Column {
              Text(
                text =
                  pluralStringResource(
                    R.plurals.settings_sheet_seed_length,
                    value.length,
                    value.length,
                    FREE_TEXT_MAX_LENGTH,
                  ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
              if (modelWaiting) SpeechModelWaitingText()
              modelDownloadMb?.let { (downloaded, total) ->
                Text(
                  text =
                    stringResource(
                      R.string.settings_sheet_model_download_progress,
                      downloaded,
                      total,
                    ),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          },
          minLines = 4,
          modifier = Modifier.fillMaxWidth(),
        )
        SaveButton(onSave, Modifier.fillMaxWidth(), value.isNotBlank())
      }
    }
    SnackbarHost(
      hostState = snackbarHostState,
      modifier =
        Modifier.fillMaxWidth()
          .then(
            if (snackbarHostState.currentSnackbarData != null) {
              Modifier.imePadding().padding(top = AppTheme.spacing.xs)
            } else {
              Modifier
            },
          ),
    )
  }
}

@Preview(name = "Seed sheet")
@Composable
private fun SeedSheetPreview() {
  AppTheme { SeedSheet("I train three times a week.", {}, {}, {}) }
}

@Preview(name = "Seed sheet with dictation")
@Composable
private fun SeedSheetDictationPreview() {
  AppTheme {
    SeedSheet(
      "I train three times a week.",
      {},
      {},
      {},
      dictationButton = DictationButtonState.Idle,
    )
  }
}
