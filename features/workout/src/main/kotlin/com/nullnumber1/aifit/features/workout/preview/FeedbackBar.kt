package com.nullnumber1.aifit.features.workout.preview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.component.DictationButton
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.component.LoadingDots
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import kotlin.time.TimeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * One line of feedback for an AI rework (F6). Shared with the run screen: while the coach is
 * working the field closes and the action turns into a progress state with a caption and elapsed
 * time, so a long request is not a bare spinner. Confirmation failures use the same error area so
 * the preview has a single way to report a failed action.
 */
@Composable
fun FeedbackBar(
  feedback: String,
  reworking: Boolean,
  error: ReworkErrorKind?,
  confirmError: Boolean,
  onFeedbackChange: (String) -> Unit,
  onRework: () -> Unit,
  onDismissConfirmError: () -> Unit,
  modifier: Modifier = Modifier,
  onDictate: () -> Unit = {},
  dictationButton: DictationButtonState = DictationButtonState.Idle,
  modelDownloadMb: Pair<Int, Int>? = null,
  dictationAvailable: Boolean = true,
  timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic,
) {
  // Count from the moment the host flips reworking, i.e. from the Rework press. remember() with the
  // transition as its key drops the previous request's value in the same composition where the
  // press happens; produceState would keep it until the first tick and show a stale late caption.
  // The source is injected so a test can advance virtual time instead of waiting for wall time.
  val elapsedSeconds = remember(reworking, timeSource) { mutableLongStateOf(0L) }
  LaunchedEffect(reworking, timeSource) {
    if (!reworking) return@LaunchedEffect
    val startedAt = timeSource.markNow()
    while (isActive) {
      delay(REWORK_TICK_MS)
      elapsedSeconds.longValue = maxOf(0L, (timeSource.markNow() - startedAt).inWholeSeconds)
    }
  }
  // A rework owns the field, but that is not dictation: keep the normal "Dictate" label and make
  // the control inert rather than reporting "Dictation in progress" to TalkBack (F11).
  val dictateState = if (reworking) DictationButtonState.Idle else dictationButton
  val downloadMb = modelDownloadMb
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
  ) {
    OutlinedTextField(
      value = feedback,
      onValueChange = onFeedbackChange,
      label = { Text(stringResource(R.string.preview_feedback_label)) },
      trailingIcon =
        if (dictationAvailable) {
          { DictationButton(state = dictateState, onClick = onDictate, enabled = !reworking) }
        } else {
          null
        },
      supportingText =
        if (downloadMb == null) {
          null
        } else {
          {
            val (downloaded, total) = downloadMb
            Text(
              text =
                pluralStringResource(
                  R.plurals.preview_model_download_progress,
                  downloaded,
                  downloaded,
                  total,
                ),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        },
      singleLine = true,
      enabled = !reworking,
      modifier = Modifier.fillMaxWidth(),
    )
    if (error != null) {
      Text(
        text = error.message(),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
      )
    }
    if (confirmError) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = stringResource(R.string.preview_confirm_error),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
          modifier = Modifier.weight(1f),
        )
        IconButton(
          onClick = onDismissConfirmError,
          modifier = Modifier.heightIn(min = AppTheme.sizes.touchTarget),
        ) {
          Icon(
            Icons.Default.Close,
            contentDescription = stringResource(R.string.preview_dismiss_confirm_error),
          )
        }
      }
    }
    Row(
      modifier = Modifier.fillMaxWidth(),
      // Keep the Rework button where it was; only the progress state uses a leading group.
      horizontalArrangement =
        if (reworking) Arrangement.spacedBy(AppTheme.spacing.s) else Arrangement.End,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (reworking) {
        ReworkProgress(elapsedSeconds = elapsedSeconds.longValue)
      } else {
        Button(
          onClick = onRework,
          enabled = feedback.isNotBlank(),
          modifier = Modifier.heightIn(min = AppTheme.sizes.touchTarget),
        ) {
          Text(stringResource(R.string.preview_rework))
        }
      }
    }
  }
}

/** Progress, stage caption and elapsed seconds of a running rework request (F6). */
@Composable
private fun ReworkProgress(elapsedSeconds: Long) {
  val captionColor = LocalContentColor.current
  val caption =
    stringResource(
      if (elapsedSeconds >= REWORK_LATE_AFTER_SECONDS) {
        R.string.preview_rework_late
      } else {
        R.string.preview_reworking
      },
    )
  // The dots are inline content, not a trailing row slot: they wrap with the last word of the
  // caption. The placeholder has a fixed width, so the wave never moves the text or rewraps it.
  val dotSize = AppTheme.sizes.loadingDot
  val slotWidth = AppTheme.spacing.xs + dotSize * 3 + AppTheme.spacing.xxs * 2
  val slotHeight = dotSize * 1.5f
  val density = LocalDensity.current
  val placeholderWidth = with(density) { slotWidth.toSp() }
  val placeholderHeight = with(density) { slotHeight.toSp() }
  val dotsId = "rework-dots"
  val inlineContent =
    remember(captionColor, placeholderWidth, placeholderHeight) {
      mapOf(
        dotsId to
          InlineTextContent(
            Placeholder(
              width = placeholderWidth,
              height = placeholderHeight,
              placeholderVerticalAlign = PlaceholderVerticalAlign.AboveBaseline,
            ),
          ) {
            // Whitespace before the dots belongs to the slot, not to the caption's last line.
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
              LoadingDots(color = captionColor)
            }
          },
      )
    }
  Row(
    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    LoadingIndicator()
    Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xxs)) {
      Text(
        // The inline placeholder is decorative: keep the caption readable to semantics and to
        // lookups by its exact resource text.
        modifier = Modifier.semantics { text = AnnotatedString(caption) },
        text =
          buildAnnotatedString {
            append(caption)
            appendInlineContent(dotsId)
          },
        inlineContent = inlineContent,
        style = MaterialTheme.typography.bodyLarge,
        color = captionColor,
      )
      Text(
        text =
          pluralStringResource(
            R.plurals.preview_rework_elapsed,
            elapsedSeconds.toInt(),
            elapsedSeconds,
          ),
        style = AppTheme.numerals.chip,
        color = captionColor,
      )
    }
  }
}

/** Same late threshold as generation (F4): a second caption keeps a long request explanatory. */
internal const val REWORK_LATE_AFTER_SECONDS: Long = 10L

private const val REWORK_TICK_MS = 1_000L

@Composable
private fun ReworkErrorKind.message(): String =
  stringResource(
    when (this) {
      ReworkErrorKind.NotConfigured -> R.string.preview_error_not_configured
      ReworkErrorKind.Offline -> R.string.preview_error_offline
      ReworkErrorKind.Timeout -> R.string.preview_error_timeout
      ReworkErrorKind.Unauthorized -> R.string.preview_error_unauthorized
      ReworkErrorKind.RateLimited -> R.string.preview_error_rate_limited
      ReworkErrorKind.Rejected -> R.string.preview_error_rejected
      ReworkErrorKind.Server -> R.string.preview_error_server
      ReworkErrorKind.InvalidAnswer -> R.string.preview_error_invalid_answer
      ReworkErrorKind.CatalogUnavailable -> R.string.preview_error_catalog_unavailable
      ReworkErrorKind.NothingToRework -> R.string.preview_error_nothing_to_rework
    },
  )

@Preview
@Composable
private fun FeedbackBarPreview() {
  AppTheme {
    Surface {
      FeedbackBar(
        feedback = "Less pressing overhead",
        reworking = false,
        error = ReworkErrorKind.NothingToRework,
        confirmError = true,
        onFeedbackChange = {},
        onRework = {},
        onDismissConfirmError = {},
      )
    }
  }
}

@Preview
@Composable
private fun ReworkingFeedbackBarPreview() {
  AppTheme {
    Surface {
      FeedbackBar(
        feedback = "Make the metcon harder",
        reworking = true,
        error = null,
        confirmError = false,
        onFeedbackChange = {},
        onRework = {},
        onDismissConfirmError = {},
      )
    }
  }
}
