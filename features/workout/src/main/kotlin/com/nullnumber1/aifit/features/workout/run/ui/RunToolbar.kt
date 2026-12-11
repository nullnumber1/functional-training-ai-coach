package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R

/** Test hook: locates the play control so a test can assert its absence on untimed blocks. */
internal const val RUN_START_PAUSE_TAG = "run_start_pause"

/** Test hook: locates the toolbar overflow control at narrow widths and large fonts. */
internal const val RUN_TOOLBAR_OVERFLOW_TAG = "run_toolbar_overflow"

/** Test hook: locates the toolbar overflow menu items after opening the menu. */
internal const val RUN_TOOLBAR_OVERFLOW_ITEM_TAG = "run_toolbar_overflow_item"

private data class RunAction(val label: String, val onClick: () -> Unit)

/**
 * Run controls at the bottom of the screen: no FAB (DESIGN.md, "Expressive elements"). The
 * start/pause icon follows the timer and exists only for formats with a clock; round, finish and
 * block actions appear only when the format offers them. Adjacent controls keep a `spacing.xs`
 * gap. Secondary actions that cannot fit on one line move into the toolbar overflow menu rather
 * than being shrunk or clipped (Material 3 floating toolbar pattern).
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
  val overflowLabel = stringResource(R.string.run_menu)
  val actions =
    buildList {
      if (state.canCountRounds) {
        add(RunAction(stringResource(R.string.run_add_round), onRoundTap))
      }
      // On the last block "Finish workout" already calls onFinish, so an early-finish action
      // would be a second button with the same destination.
      if (state.canFinishEarly && !state.isLastBlock) {
        add(RunAction(stringResource(R.string.run_finish), onFinish))
      }
      add(
        RunAction(
          stringResource(
            if (state.isLastBlock) R.string.run_finish_workout else R.string.run_next_block,
          ),
          if (state.isLastBlock) onFinish else onNextBlock,
        ),
      )
    }
  val density = LocalDensity.current
  val direction = LocalLayoutDirection.current
  val textMeasurer = rememberTextMeasurer()
  var menuExpanded by remember { mutableStateOf(false) }
  BoxWithConstraints(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
    val padding = FloatingToolbarDefaults.ContentPadding
    val innerWidth =
      maxWidth -
        with(density) {
          padding.calculateStartPadding(direction) + padding.calculateEndPadding(direction)
        } -
        // The toolbar balances interactive targets with extra padding around its content.
        AppTheme.spacing.m * 2
    val reserved =
      if (state.timerAvailable) AppTheme.sizes.touchTarget + AppTheme.spacing.xs else 0.dp
    val actionWidths =
      actions.map { action ->
        val textWidth =
          with(density) {
            textMeasurer.measure(AnnotatedString(action.label), MaterialTheme.typography.labelLarge)
              .size
              .width
              .toDp()
          }
        (textWidth + AppTheme.spacing.s * 2).coerceAtLeast(AppTheme.sizes.primaryAction) +
          AppTheme.spacing.xs
      }
    var used = 0.dp
    var visible = 0
    while (visible < actions.size) {
      val addition = actionWidths[visible] + if (visible == 0) 0.dp else AppTheme.spacing.xs
      if (used + addition > innerWidth - reserved) break
      used += addition
      visible += 1
    }
    HorizontalFloatingToolbar(
      expanded = true,
      colors = FloatingToolbarDefaults.standardFloatingToolbarColors(),
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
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
        actions.take(visible).forEach { action -> ToolbarAction(action) }
        if (visible < actions.size) {
          Box {
            IconButton(
              onClick = { menuExpanded = true },
              modifier =
                Modifier
                  .size(AppTheme.sizes.touchTarget)
                  .testTag(RUN_TOOLBAR_OVERFLOW_TAG)
                  .semantics { contentDescription = overflowLabel },
            ) {
              Icon(Icons.Default.MoreVert, contentDescription = null)
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
              actions.drop(visible).forEach { action ->
                DropdownMenuItem(
                  text = { Text(action.label) },
                  onClick = {
                    menuExpanded = false
                    action.onClick()
                  },
                  modifier = Modifier.testTag(RUN_TOOLBAR_OVERFLOW_ITEM_TAG),
                )
              }
            }
          }
        }
      }
    }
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
private fun ToolbarAction(action: RunAction) {
  FilledTonalButton(
    onClick = action.onClick,
    contentPadding = PaddingValues(horizontal = AppTheme.spacing.s, vertical = AppTheme.spacing.xs),
    modifier = Modifier.heightIn(min = AppTheme.sizes.touchTarget),
  ) {
    Text(text = action.label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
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
