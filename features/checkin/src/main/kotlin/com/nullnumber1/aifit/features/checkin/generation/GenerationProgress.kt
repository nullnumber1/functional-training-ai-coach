package com.nullnumber1.aifit.features.checkin.generation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ai.structured.WorkoutStreamProgress
import com.nullnumber1.aifit.core.ai.structured.WorkoutStreamStage
import com.nullnumber1.aifit.core.ui.component.LoadingDots
import com.nullnumber1.aifit.core.ui.component.StatTile
import com.nullnumber1.aifit.core.ui.label.DosePart
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.checkin.R

/**
 * Shared F4 progress state: an Expressive indicator with a short explanation that changes when the
 * request takes long, plus an optional way to abort it. The live counters are supplied by the host;
 * this composable holds no state of its own.
 */
@Composable
fun GenerationProgress(
  modifier: Modifier = Modifier,
  late: Boolean = false,
  onCancel: (() -> Unit)? = null,
  progress: WorkoutStreamProgress? = null,
  elapsedSeconds: Int? = null,
) {
  Column(
    modifier = modifier.fillMaxSize().padding(horizontal = AppTheme.spacing.l),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.l, Alignment.CenterVertically),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    LoadingIndicator()
    val captionColor = LocalContentColor.current
    val caption = captionRes(late, progress?.stage)
    Row(horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
      // A weighted caption cannot squeeze the dots to zero width at fontScale = 2f (#453).
      Text(
        // LastBaseline follows a wrapped caption down to its final line (audit of 11 December).
        modifier = Modifier.alignBy(LastBaseline).weight(1f, fill = false),
        text = stringResource(caption),
        style = MaterialTheme.typography.bodyLarge,
        color = captionColor,
      )
      // The row's bottom alignment line sits on the caption baseline, not below its descenders.
      LoadingDots(modifier = Modifier.alignBy { it.measuredHeight }, color = captionColor)
    }
    val blocksReady = progress?.completedBlocks?.takeIf { it > 0 }
    // No empty column in the idle state: existing golden screenshots keep their spacing.
    if (blocksReady != null || elapsedSeconds != null) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xxs),
      ) {
        if (blocksReady != null) {
          BlocksReady(blocksReady)
        }
        if (elapsedSeconds != null) {
          Text(
            modifier = Modifier.semantics { testTag = GenerationTags.ELAPSED },
            text =
              pluralStringResource(
                R.plurals.today_generating_elapsed,
                elapsedSeconds,
                elapsedSeconds,
              ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
    if (onCancel != null) {
      TextButton(
        onClick = onCancel,
        modifier =
          Modifier.heightIn(min = AppTheme.sizes.touchTarget).semantics {
            testTag = GenerationTags.CANCEL
          },
      ) {
        Text(text = stringResource(R.string.today_cancel))
      }
    }
  }
}

/** The stage caption, with the late variant only while the request is still connecting. */
private fun captionRes(late: Boolean, stage: WorkoutStreamStage?): Int =
  when (stage) {
    null,
    WorkoutStreamStage.Connecting ->
      if (late) R.string.today_generating_late else R.string.today_generating
    WorkoutStreamStage.Receiving -> R.string.today_generating_receiving
    WorkoutStreamStage.Validating -> R.string.today_generating_validating
    WorkoutStreamStage.Repairing -> R.string.today_generating_repairing
  }

/**
 * Stream progress after the first block: the ready-block count as a key-number tile. The raw
 * received-character count is deliberately not shown, it is a technical detail of the stream that
 * changes several times a second. The tile is exposed as one state description so a screen reader
 * hears "2 blocks ready" instead of two separate numbers.
 */
@Composable
private fun BlocksReady(count: Int) {
  val ready = pluralStringResource(R.plurals.today_generating_blocks, count, count)
  val unit = pluralStringResource(R.plurals.today_generating_blocks_unit, count)
  Box(
    modifier =
      Modifier.clearAndSetSemantics {
        testTag = GenerationTags.BLOCKS
        stateDescription = ready
      },
  ) {
    StatTile(part = DosePart(count.toString(), unit))
  }
}

/** Test tags for the F4 progress controls that are easy to confuse with other screen actions. */
internal object GenerationTags {
  const val CANCEL = "generation-cancel"
  const val BLOCKS = "generation-blocks"
  const val ELAPSED = "generation-elapsed"
}

@Preview
@Composable
private fun GenerationProgressPreview() {
  AppTheme { Surface { GenerationProgress() } }
}

@Preview
@Composable
private fun LateGenerationProgressPreview() {
  AppTheme { Surface { GenerationProgress(late = true, onCancel = {}) } }
}

@Preview
@Composable
private fun StreamingGenerationProgressPreview() {
  AppTheme {
    Surface {
      GenerationProgress(
        progress =
          WorkoutStreamProgress(
            WorkoutStreamStage.Receiving,
            receivedChars = 420,
            completedBlocks = 2,
          ),
        elapsedSeconds = 12,
        onCancel = {},
      )
    }
  }
}
