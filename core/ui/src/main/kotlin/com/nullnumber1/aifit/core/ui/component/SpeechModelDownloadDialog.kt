package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.R
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import kotlin.math.roundToInt

/**
 * Shared F11 confirmation: the recognition model is downloaded only after an explicit choice, and
 * [totalBytes] is shown before any network call. Every exit except [onDownload] is [onCancel], so a
 * dismissed dialog never starts a download.
 */
@Composable
fun SpeechModelDownloadDialog(
  totalBytes: Long,
  onDownload: () -> Unit,
  onCancel: () -> Unit,
  modifier: Modifier = Modifier,
) {
  AlertDialog(
    onDismissRequest = onCancel,
    modifier = modifier.testTag(SpeechModelDownloadTags.DIALOG),
    title = {
      Text(
        text = stringResource(R.string.speech_model_download_title),
        modifier = Modifier.testTag(SpeechModelDownloadTags.TITLE),
      )
    },
    text = {
      Text(
        text =
          stringResource(
            R.string.speech_model_download_body,
            (totalBytes / BYTES_PER_MB).roundToInt(),
          ),
        modifier = Modifier.testTag(SpeechModelDownloadTags.TEXT),
      )
    },
    confirmButton = {
      TextButton(
        onClick = onDownload,
        modifier =
          Modifier.heightIn(min = AppTheme.sizes.touchTarget)
            .testTag(SpeechModelDownloadTags.CONFIRM),
      ) {
        Text(stringResource(R.string.speech_model_download))
      }
    },
    dismissButton = {
      TextButton(
        onClick = onCancel,
        modifier =
          Modifier.heightIn(min = AppTheme.sizes.touchTarget)
            .testTag(SpeechModelDownloadTags.DISMISS),
      ) {
        Text(stringResource(R.string.speech_model_cancel))
      }
    },
  )
}

/** Test tags for the parts checked at double font scale. */
object SpeechModelDownloadTags {
  const val DIALOG = "speech-model-download-dialog"
  const val TITLE = "speech-model-download-title"
  const val TEXT = "speech-model-download-text"
  const val CONFIRM = "speech-model-download-confirm"
  const val DISMISS = "speech-model-download-dismiss"
}

private const val BYTES_PER_MB = 1_000_000.0

@Preview(name = "Speech model download dialog, light")
@Composable
private fun SpeechModelDownloadDialogLightPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
    SpeechModelDownloadDialog(totalBytes = 247_400_177L, onDownload = {}, onCancel = {})
  }
}

@Preview(name = "Speech model download dialog, dark")
@Composable
private fun SpeechModelDownloadDialogDarkPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Dark)) {
    SpeechModelDownloadDialog(totalBytes = 247_400_177L, onDownload = {}, onCancel = {})
  }
}
