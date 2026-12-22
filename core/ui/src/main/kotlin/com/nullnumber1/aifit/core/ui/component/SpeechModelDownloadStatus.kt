package com.nullnumber1.aifit.core.ui.component

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.R
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/**
 * The visible part of a speech-model download, shared by the dictation surfaces (F11) and settings
 * (F14): the wait for a connection, progress with a determinate indicator, an installing state, or
 * a failure with its reason.
 */
sealed interface SpeechDownloadStatus {
  data object WaitingForConnection : SpeechDownloadStatus

  data class Downloading(val downloadedBytes: Long, val totalBytes: Long) : SpeechDownloadStatus

  data object Installing : SpeechDownloadStatus

  data class Failed(val reason: SpeechDownloadFailure) : SpeechDownloadStatus
}

enum class SpeechDownloadFailure {
  Network,
  Checksum,
  Storage,
}

@StringRes
fun SpeechDownloadFailure.messageRes(): Int =
  when (this) {
    SpeechDownloadFailure.Network -> R.string.speech_model_failure_network
    SpeechDownloadFailure.Checksum -> R.string.speech_model_failure_checksum
    SpeechDownloadFailure.Storage -> R.string.speech_model_failure_storage
  }

/**
 * One status block for a speech-model download. [onRetry] draws the retry action; a host whose row
 * already retries on tap (settings) passes null. [onCancel] draws the cancel action of a waiting
 * download in the same way. [progressTag] lets a host keep its own test tag on the indicator.
 */
@Composable
fun SpeechModelDownloadStatus(
  status: SpeechDownloadStatus,
  modifier: Modifier = Modifier,
  progressTag: String = SpeechModelDownloadStatusTags.PROGRESS,
  onRetry: (() -> Unit)? = null,
  onCancel: (() -> Unit)? = null,
) {
  Column(
    modifier = modifier,
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
  ) {
    when (status) {
      SpeechDownloadStatus.WaitingForConnection -> {
        SpeechStatusText(stringResource(R.string.speech_model_waiting))
        if (onCancel != null) {
          SpeechStatusAction(
            stringResource(R.string.speech_model_cancel),
            onCancel,
            Modifier.testTag(SpeechModelDownloadStatusTags.CANCEL),
          )
        }
      }
      is SpeechDownloadStatus.Downloading ->
        // One merged node: the label, the size and the progress read as one announcement, and the
        // indicator's widened touch bounds do not count as a separate control next to the label.
        Column(
          modifier = Modifier.testTag(progressTag).semantics(mergeDescendants = true) {},
          verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
        ) {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
            itemVerticalAlignment = Alignment.CenterVertically,
          ) {
            SpeechStatusText(stringResource(R.string.speech_model_downloading))
            StatusBadge(
              label =
                stringResource(
                  R.string.speech_model_download_progress,
                  status.downloadedBytes.toMegabytes(),
                  status.totalBytes.toMegabytes(),
                ),
              tone = BadgeTone.Neutral,
              // Large fonts on a narrow screen: the size wraps instead of running past the badge.
              wrapLabel = true,
            )
          }
          val progress =
            (status.downloadedBytes.toFloat() / status.totalBytes.coerceAtLeast(1L)).coerceIn(
              0f,
              1f,
            )
          LinearWavyProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        }
      SpeechDownloadStatus.Installing ->
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
        ) {
          LoadingIndicator(Modifier.testTag(progressTag))
          SpeechStatusText(stringResource(R.string.speech_model_installing))
        }
      is SpeechDownloadStatus.Failed -> {
        SpeechStatusText(stringResource(status.reason.messageRes()))
        if (onRetry != null) {
          SpeechStatusAction(
            stringResource(R.string.speech_model_retry),
            onRetry,
            Modifier.testTag(SpeechModelDownloadStatusTags.RETRY),
          )
        }
      }
    }
  }
}

/**
 * The wait for a connection in the supporting text of a dictation field, where the other screens
 * show the progress of the download.
 */
@Composable
fun SpeechModelWaitingText(modifier: Modifier = Modifier) {
  Text(
    text = stringResource(R.string.speech_model_waiting),
    modifier = modifier,
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurface,
  )
}

@Composable
private fun SpeechStatusAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
  TextButton(
    onClick = onClick,
    modifier = modifier.heightIn(min = AppTheme.sizes.touchTarget),
    contentPadding = PaddingValues(horizontal = AppTheme.spacing.s, vertical = AppTheme.spacing.xs),
  ) {
    Text(text)
  }
}

@Composable
private fun SpeechStatusText(text: String) {
  Text(
    text,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
}

/** Whole megabytes for the model rows: 247 400 177 bytes reads as 247 MB. */
private fun Long.toMegabytes(): Int = ((this + HALF_MEGABYTE) / BYTES_IN_MEGABYTE).toInt()

private const val BYTES_IN_MEGABYTE = 1_000_000L
private const val HALF_MEGABYTE = BYTES_IN_MEGABYTE / 2

/** Test tags for the parts of the status that carry no text. */
object SpeechModelDownloadStatusTags {
  const val PROGRESS = "speech-model-download-progress"
  const val RETRY = "speech-model-download-retry"
  const val CANCEL = "speech-model-download-cancel"
}

@Preview(name = "Speech model download status, waiting")
@Composable
private fun SpeechModelDownloadStatusWaitingPreview() {
  AppTheme {
    Surface {
      SpeechModelDownloadStatus(SpeechDownloadStatus.WaitingForConnection, onCancel = {})
    }
  }
}

@Preview(name = "Speech model waiting text")
@Composable
private fun SpeechModelWaitingTextPreview() {
  AppTheme { Surface { SpeechModelWaitingText() } }
}

@Preview(name = "Speech model download status, downloading")
@Composable
private fun SpeechModelDownloadStatusDownloadingPreview() {
  AppTheme {
    Surface {
      SpeechModelDownloadStatus(SpeechDownloadStatus.Downloading(45_000_000L, 247_400_177L))
    }
  }
}

@Preview(name = "Speech model download status, failed")
@Composable
private fun SpeechModelDownloadStatusFailedPreview() {
  AppTheme {
    Surface {
      SpeechModelDownloadStatus(
        status = SpeechDownloadStatus.Failed(SpeechDownloadFailure.Network),
        onRetry = {},
      )
    }
  }
}
