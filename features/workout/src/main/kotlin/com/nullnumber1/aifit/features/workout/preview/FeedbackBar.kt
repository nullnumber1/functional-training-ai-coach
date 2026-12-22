package com.nullnumber1.aifit.features.workout.preview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import com.nullnumber1.aifit.core.model.FREE_TEXT_MAX_LENGTH
import com.nullnumber1.aifit.core.ui.component.DictationButton
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.component.LoadingDots
import com.nullnumber1.aifit.core.ui.component.SpeechModelWaitingText
import com.nullnumber1.aifit.core.ui.component.limitInput
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import kotlin.math.roundToInt
import kotlin.time.TimeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * One line of feedback for an AI rework (F6), edited in the caller's [TextFieldState]. The text
 * never travels through a UI state, so an older value cannot come back and move the cursor (#688).
 */
@Composable
fun FeedbackBar(
  feedbackField: TextFieldState,
  reworking: Boolean,
  error: ReworkErrorKind?,
  confirmError: Boolean,
  onRework: () -> Unit,
  onDismissConfirmError: () -> Unit,
  modifier: Modifier = Modifier,
  onCancel: (() -> Unit)? = null,
  onDictate: () -> Unit = {},
  dictationButton: DictationButtonState = DictationButtonState.Idle,
  modelDownloadMb: Pair<Int, Int>? = null,
  modelWaiting: Boolean = false,
  dictationAvailable: Boolean = true,
  timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic,
) {
  FeedbackBarLayout(
    canRework = feedbackField.text.isNotBlank(),
    reworking = reworking,
    error = error,
    confirmError = confirmError,
    onRework = onRework,
    onDismissConfirmError = onDismissConfirmError,
    modifier = modifier,
    onCancel = onCancel,
    onDictate = onDictate,
    dictationButton = dictationButton,
    modelDownloadMb = modelDownloadMb,
    modelWaiting = modelWaiting,
    dictationAvailable = dictationAvailable,
    timeSource = timeSource,
  ) { trailingIcon, supportingText ->
    OutlinedTextField(
      state = feedbackField,
      // In a low window the field scrolls over the tertiary patch of the TonalBackground, too dark
      // for onSurfaceVariant in Vibrant palettes (DESIGN.md, "Color and contrast").
      label = { Text(stringResource(R.string.preview_feedback_label)) },
      colors =
        OutlinedTextFieldDefaults.colors(
          focusedLabelColor = MaterialTheme.colorScheme.onSurface,
          unfocusedLabelColor = MaterialTheme.colorScheme.onSurface,
        ),
      trailingIcon = trailingIcon,
      supportingText = supportingText,
      inputTransformation = FreeTextLimit,
      lineLimits = TextFieldLineLimits.SingleLine,
      enabled = !reworking,
      modifier = Modifier.fillMaxWidth(),
    )
  }
}

/**
 * The same line for a host that keeps the text in its own state, such as the Adjust sheet. The new
 * value must reach this call in the same composition: inside a subcomposition it comes one pass
 * late and the cursor is lost, so use the [TextFieldState] overload there (#688).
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
  onCancel: (() -> Unit)? = null,
  onDictate: () -> Unit = {},
  dictationButton: DictationButtonState = DictationButtonState.Idle,
  modelDownloadMb: Pair<Int, Int>? = null,
  modelWaiting: Boolean = false,
  dictationAvailable: Boolean = true,
  timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic,
) {
  FeedbackBarLayout(
    canRework = feedback.isNotBlank(),
    reworking = reworking,
    error = error,
    confirmError = confirmError,
    onRework = onRework,
    onDismissConfirmError = onDismissConfirmError,
    modifier = modifier,
    onCancel = onCancel,
    onDictate = onDictate,
    dictationButton = dictationButton,
    modelDownloadMb = modelDownloadMb,
    modelWaiting = modelWaiting,
    dictationAvailable = dictationAvailable,
    timeSource = timeSource,
  ) { trailingIcon, supportingText ->
    OutlinedTextField(
      value = feedback,
      onValueChange = onFeedbackChange,
      label = { Text(stringResource(R.string.preview_feedback_label)) },
      trailingIcon = trailingIcon,
      supportingText = supportingText,
      singleLine = true,
      enabled = !reworking,
      modifier = Modifier.fillMaxWidth(),
    )
  }
}

/** The shared cap on free text (#14), applied to what is typed or pasted. */
private val FreeTextLimit = InputTransformation { limitInput(FREE_TEXT_MAX_LENGTH) }

/**
 * Everything around the feedback field. Shared with the run screen: while the coach is working the
 * field closes and the action turns into a progress state with a caption and elapsed time, so a
 * long request is not a bare spinner. Confirmation failures use the same error area so the preview
 * has a single way to report a failed action.
 */
@Composable
private fun FeedbackBarLayout(
  canRework: Boolean,
  reworking: Boolean,
  error: ReworkErrorKind?,
  confirmError: Boolean,
  onRework: () -> Unit,
  onDismissConfirmError: () -> Unit,
  onCancel: (() -> Unit)?,
  onDictate: () -> Unit,
  dictationButton: DictationButtonState,
  modelDownloadMb: Pair<Int, Int>?,
  modelWaiting: Boolean,
  dictationAvailable: Boolean,
  timeSource: TimeSource.WithComparableMarks,
  modifier: Modifier = Modifier,
  field:
    @Composable
    (
      trailingIcon: (@Composable () -> Unit)?,
      supportingText: (@Composable () -> Unit)?,
    ) -> Unit,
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
    val trailingIcon: (@Composable () -> Unit)? =
      if (dictationAvailable) {
        { DictationButton(state = dictateState, onClick = onDictate, enabled = !reworking) }
      } else {
        null
      }
    val supportingText: (@Composable () -> Unit)? =
      if (modelWaiting) {
        { SpeechModelWaitingText() }
      } else if (downloadMb == null) {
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
      }
    field(trailingIcon, supportingText)
    if (error != null) {
      Text(
        text = error.message(),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
      )
    }
    if (confirmError) ConfirmErrorRow(onDismissConfirmError)
    Row(
      modifier = Modifier.fillMaxWidth(),
      // Keep the Rework button where it was; only the progress state uses a leading group.
      horizontalArrangement =
        if (reworking) Arrangement.spacedBy(AppTheme.spacing.s) else Arrangement.End,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (reworking) {
        ReworkProgress(elapsedSeconds = elapsedSeconds.longValue)
        if (onCancel != null) {
          TextButton(
            onClick = onCancel,
            modifier =
              Modifier.heightIn(min = AppTheme.sizes.touchTarget).semantics {
                testTag = FeedbackBarTags.CANCEL
              },
          ) {
            Text(stringResource(R.string.preview_rework_cancel))
          }
        }
      } else {
        Button(
          onClick = onRework,
          enabled = canRework,
          modifier = Modifier.heightIn(min = AppTheme.sizes.touchTarget),
        ) {
          Text(stringResource(R.string.preview_rework))
        }
      }
    }
  }
}

/** A suggested exercise was not added to the catalog (F5): the reason and its dismissal. */
@Composable
internal fun ConfirmErrorRow(onDismiss: () -> Unit, modifier: Modifier = Modifier) {
  Row(
    modifier = modifier.fillMaxWidth(),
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
      onClick = onDismiss,
      modifier = Modifier.heightIn(min = AppTheme.sizes.touchTarget),
    ) {
      Icon(
        Icons.Default.Close,
        contentDescription = stringResource(R.string.preview_dismiss_confirm_error),
      )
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
  // The dots are placed from the caption's own last line, not in a trailing row slot: they follow
  // the last word even when the caption wraps, at any width and font scale. The end padding is
  // constant, so the wave never reflows the text.
  val dotSize = AppTheme.sizes.loadingDot
  val dotsWidth = dotSize * 3 + AppTheme.spacing.xxs * 2
  val (gapPx, dotsHeightPx) =
    with(LocalDensity.current) { AppTheme.spacing.xs.toPx() to (dotSize * 1.5f).toPx() }
  val captionLayout = remember(caption) { mutableStateOf<TextLayoutResult?>(null) }
  Row(
    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    LoadingIndicator()
    Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xxs)) {
      Box {
        Text(
          text = caption,
          style = MaterialTheme.typography.bodyLarge,
          color = captionColor,
          modifier = Modifier.padding(end = AppTheme.spacing.xs + dotsWidth),
          onTextLayout = { captionLayout.value = it },
        )
        val layout = captionLayout.value
        if (layout != null) {
          val lastLine = layout.lineCount - 1
          LoadingDots(
            color = captionColor,
            modifier =
              Modifier.offset {
                IntOffset(
                  (layout.getLineRight(lastLine) + gapPx).roundToInt(),
                  (layout.getLineBaseline(lastLine) - dotsHeightPx).roundToInt(),
                )
              },
          )
        }
      }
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

/** The cancel control is easy to confuse with the sheet and confirmation dismiss actions. */
internal object FeedbackBarTags {
  const val CANCEL = "rework-cancel"
}

/** Actionable text under the feedback field; offline uses the no-connection copy (F4, F6). */
internal fun ReworkErrorKind.bodyRes(): Int =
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
  }

@Composable private fun ReworkErrorKind.message(): String = stringResource(bodyRes())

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
