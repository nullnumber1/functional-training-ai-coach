package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R

/** Test hook: locates the play control so a test can assert its absence on untimed blocks. */
internal const val RUN_START_PAUSE_TAG = "run_start_pause"

/**
 * Run controls at the bottom of the screen: no FAB (DESIGN.md, "Expressive elements"). The
 * start/pause icon follows the timer and exists only for formats with a clock; round, finish and
 * block actions appear only when the format offers them.
 */
@Composable
fun RunToolbar(
  state: RunUiState,
  onStartPause: () -> Unit,
  onNextBlock: () -> Unit,
  onRoundTap: () -> Unit,
  onFinish: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val (labelRes, running) = startControl(state.timer)
  val startLabel = stringResource(labelRes)
  HorizontalFloatingToolbar(
    expanded = true,
    modifier = modifier,
    colors = FloatingToolbarDefaults.standardFloatingToolbarColors(),
  ) {
    if (state.timerAvailable) {
      IconButton(
        onClick = onStartPause,
        modifier =
          Modifier.size(AppTheme.sizes.touchTarget).testTag(RUN_START_PAUSE_TAG).semantics {
            contentDescription = startLabel
          },
      ) {
        if (running) PauseIcon() else Icon(Icons.Default.PlayArrow, contentDescription = null)
      }
    }
    if (state.canCountRounds) {
      ToolbarAction(label = stringResource(R.string.run_add_round), onClick = onRoundTap)
    }
    // On the last block "Finish workout" already calls onFinish, so an early-finish action would
    // be a second button with the same destination.
    if (state.canFinishEarly && !state.isLastBlock) {
      ToolbarAction(label = stringResource(R.string.run_finish), onClick = onFinish)
    }
    ToolbarAction(
      label =
        stringResource(
          if (state.isLastBlock) R.string.run_finish_workout else R.string.run_next_block,
        ),
      onClick = if (state.isLastBlock) onFinish else onNextBlock,
    )
  }
}

/** Label and pause state of the start control; Done starts again instead of pausing. */
private fun startControl(timer: TimerUi?): Pair<Int, Boolean> =
  when {
    timer == null || timer.phase == RunPhase.Ready || timer.phase == RunPhase.Finished ->
      R.string.run_start to false
    timer.paused -> R.string.run_resume to false
    else -> R.string.run_pause to true
  }

/**
 * The core icon set has no pause glyph; two bars in the current content colour keep it on-theme.
 */
@Composable
private fun PauseIcon() {
  Row(
    modifier = Modifier.size(AppTheme.spacing.l),
    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
  ) {
    repeat(2) {
      Box(
        Modifier.weight(1f)
          .fillMaxHeight()
          .background(LocalContentColor.current, MaterialTheme.shapes.small),
      )
    }
  }
}

@Composable
private fun ToolbarAction(label: String, onClick: () -> Unit) {
  FilledTonalButton(
    onClick = onClick,
    contentPadding = PaddingValues(horizontal = AppTheme.spacing.s, vertical = AppTheme.spacing.xs),
    modifier = Modifier.heightIn(min = AppTheme.sizes.touchTarget),
  ) {
    Text(text = label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
  }
}

@Preview(name = "Run toolbar")
@Composable
private fun RunToolbarPreview() {
  AppTheme {
    Surface {
      RunToolbar(
        state = sampleRunState().copy(canCountRounds = true, canFinishEarly = true),
        onStartPause = {},
        onNextBlock = {},
        onRoundTap = {},
        onFinish = {},
      )
    }
  }
}
