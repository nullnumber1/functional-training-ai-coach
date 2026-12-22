package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A block change or the end of the clock gives the bar a new meaning under the finger; taps in this
 * window belong to the old bar. The start button blocks itself for the same time.
 */
internal const val BLOCK_CHANGE_TAP_DELAY_MS = 500L

/** Test hook: locates the play control so a test can assert its absence on untimed blocks. */
internal const val RUN_START_PAUSE_TAG = "run_start_pause"

/** Test hook: locates the toolbar overflow control at narrow widths and large fonts. */
internal const val RUN_TOOLBAR_OVERFLOW_TAG = "run_toolbar_overflow"

/** Test tag of the floating toolbar surface. */
internal const val RUN_TOOLBAR_SURFACE_TAG = "run_toolbar_surface"

/** Test hook: locates the toolbar overflow menu items after opening the menu. */
internal const val RUN_TOOLBAR_OVERFLOW_ITEM_TAG = "run_toolbar_overflow_item"

/** Test hook: locates each action button in the toolbar. */
internal const val RUN_TOOLBAR_ACTION_TAG = "run_toolbar_action"

/** Lower value means the action is moved to the overflow menu earlier. */
internal const val PRIORITY_EARLY_FINISH = 0
internal const val PRIORITY_NEXT_BLOCK = 1
internal const val PRIORITY_ADD_ROUND = 2
internal const val PRIORITY_FINISH_WORKOUT = 3

internal data class RunAction(
  val label: String,
  val onClick: () -> Unit,
  val keepPriority: Int,
  /** The last block's finish action must stay on the bar even when its label has to wrap. */
  val allowWrap: Boolean = false,
  /**
   * An unavailable action keeps its slot, so starting a clock never moves a button under a finger.
   */
  val enabled: Boolean = true,
)

/**
 * Run controls at the bottom of the screen: no FAB (DESIGN.md, "Expressive elements"). The
 * start/pause icon follows the timer and exists only for formats with a clock; round, finish and
 * block actions appear only when the format offers them. Adjacent controls keep a `spacing.xs` gap.
 * Secondary actions that cannot fit on one line move into the toolbar overflow menu rather than
 * being shrunk or clipped (Material 3 floating toolbar pattern).
 */
@Composable
fun RunToolbar(
  state: RunUiState,
  onStartPause: () -> Unit,
  onNextBlock: () -> Unit,
  onRoundTap: () -> Unit,
  onFinish: () -> Unit,
  modifier: Modifier = Modifier,
  /**
   * A short window puts the toolbar next to the Rest control, so it must wrap its own actions
   * instead of filling the whole row. The full-height layout keeps the bar edge-to-edge.
   */
  fillWidth: Boolean = true,
) {
  val (labelRes, running) = startControl(state.timer)
  val startLabel = stringResource(labelRes)
  val guard = rememberRunTapGuard(state)
  val actions =
    runActions(
      state,
      onRoundTap = { guard.tap(onRoundTap) },
      onFinish = { guard.finishTap(onFinish) },
      onNextBlock = { guard.tap(onNextBlock) },
    )
  val density = LocalDensity.current
  var menuExpanded by remember { mutableStateOf(false) }
  BoxWithConstraints(
    modifier = if (fillWidth) modifier.fillMaxWidth() else modifier,
    contentAlignment = Alignment.Center,
  ) {
    val innerWidth =
      innerToolbarWidth(maxWidth, density, LocalLayoutDirection.current) -
        if (state.timerAvailable) AppTheme.sizes.touchTarget + AppTheme.spacing.xs else 0.dp
    val widths = actionWidths(actions, density)
    val split =
      splitActions(
        actions,
        widths,
        innerWidth,
        overflowReserve = AppTheme.sizes.touchTarget + AppTheme.spacing.xs,
      )
    HorizontalFloatingToolbar(
      expanded = true,
      modifier = Modifier.testTag(RUN_TOOLBAR_SURFACE_TAG),
      colors = FloatingToolbarDefaults.standardFloatingToolbarColors(),
    ) {
      RunToolbarControls(
        timerAvailable = state.timerAvailable,
        startLabel = startLabel,
        running = running,
        onStartPause = { guard.startPauseTap(onStartPause) },
        visibleActions = split.visible,
        hiddenActions = split.hidden,
        menuExpanded = menuExpanded,
        onMenuChange = { menuExpanded = it },
      )
    }
  }
}

/**
 * Drops taps that were meant for the bar as it was a moment ago. A window opens at the accepted tap
 * itself, not with the timer state that follows it, so a quick second tap never gets through.
 */
private class RunTapGuard(private val scope: CoroutineScope) {
  private var barWindow: Job? = null
  private var startPauseWindow: Job? = null

  val barBlocked: Boolean
    get() = barWindow?.isActive == true

  /** Blocks every control; a window that is already open starts anew. */
  fun blockBar() {
    barWindow?.cancel()
    barWindow = window()
  }

  fun tap(action: () -> Unit) {
    if (!barBlocked) action()
  }

  /** Finish has another meaning once the clock has ended, and so do the controls around it. */
  fun finishTap(action: () -> Unit) = tap {
    blockBar()
    action()
  }

  /** Start, Pause and Resume are one button, so it blocks only itself. */
  fun startPauseTap(action: () -> Unit) = tap {
    if (startPauseWindow?.isActive != true) {
      startPauseWindow = window()
      action()
    }
  }

  private fun window(): Job = scope.launch { delay(BLOCK_CHANGE_TAP_DELAY_MS) }
}

/**
 * The guard of the bar. Only a real change opens its window: another block, or a running clock that
 * ended by itself. The first composition leaves every control immediately tappable, also with a
 * finished clock. The end that follows a Finish tap keeps the window of that tap.
 */
@Composable
private fun rememberRunTapGuard(state: RunUiState): RunTapGuard {
  val scope = rememberCoroutineScope()
  val guard = remember(scope) { RunTapGuard(scope) }
  val running = clockStarted(state.timer)
  val finished = state.timer?.phase == RunPhase.Finished
  var previousBlock by remember { mutableIntStateOf(state.blockIndex) }
  var wasRunning by remember { mutableStateOf(running) }
  LaunchedEffect(state.blockIndex, running, finished) {
    val blockChanged = state.blockIndex != previousBlock
    val clockEnded = wasRunning && finished
    previousBlock = state.blockIndex
    wasRunning = running
    if (blockChanged || (clockEnded && !guard.barBlocked)) guard.blockBar()
  }
  return guard
}

/** Labels and click handlers of the secondary actions, in toolbar order. */
@Composable
private fun runActions(
  state: RunUiState,
  onRoundTap: () -> Unit,
  onFinish: () -> Unit,
  onNextBlock: () -> Unit,
): List<RunAction> = buildList {
  if (state.canCountRounds) {
    add(
      RunAction(
        stringResource(R.string.run_add_round),
        onRoundTap,
        PRIORITY_ADD_ROUND,
        enabled = roundCountingAvailable(state),
      ),
    )
  }
  // On the last block "Finish workout" already calls onFinish, so an early-finish action
  // would be a second button with the same destination.
  if (state.canFinishEarly && !state.isLastBlock) {
    add(RunAction(stringResource(R.string.run_finish), onFinish, PRIORITY_EARLY_FINISH))
  }
  add(
    RunAction(
      stringResource(
        if (state.isLastBlock) R.string.run_finish_workout else R.string.run_next_block,
      ),
      if (state.isLastBlock) onFinish else onNextBlock,
      if (state.isLastBlock) PRIORITY_FINISH_WORKOUT else PRIORITY_NEXT_BLOCK,
      allowWrap = state.isLastBlock,
    ),
  )
}

/**
 * Rounds may be counted only once the block clock has started and until it finishes. The action
 * stays in its slot in Ready and Finished so a layout change cannot move another button under the
 * finger; it just cannot be tapped.
 */
private fun roundCountingAvailable(state: RunUiState): Boolean = clockStarted(state.timer)

/** Space left for secondary actions after the toolbar content padding. */
private fun innerToolbarWidth(maxWidth: Dp, density: Density, direction: LayoutDirection): Dp {
  val padding = FloatingToolbarDefaults.ContentPadding
  return maxWidth -
    with(density) {
      padding.calculateStartPadding(direction) + padding.calculateEndPadding(direction)
    }
}

/** Width each action needs: the button's label plus its content padding and a safety gap. */
@Composable
private fun actionWidths(actions: List<RunAction>, density: Density): List<Dp> {
  val measurer = rememberTextMeasurer()
  return actions.map { action ->
    val textWidth =
      with(density) {
        measurer
          .measure(AnnotatedString(action.label), MaterialTheme.typography.labelLarge)
          .size
          .width
          .toDp()
      }
    (textWidth + AppTheme.spacing.s * 2).coerceAtLeast(AppTheme.sizes.primaryAction) +
      AppTheme.spacing.xs
  }
}

internal data class ActionSplit(val visible: List<RunAction>, val hidden: List<RunAction>)

/**
 * Keeps the highest-priority actions on the bar: finishing the workout is never hidden, the early
 * finish goes first, and adding a round is preferred to the next block. Once anything is hidden,
 * [overflowReserve] is taken from [available] so the menu button keeps its full touch target.
 * Visible buttons keep the original order; menu items are ordered by how early they are moved out.
 */
internal fun splitActions(
  actions: List<RunAction>,
  widths: List<Dp>,
  available: Dp,
  overflowReserve: Dp = 0.dp,
): ActionSplit {
  val allWidth =
    widths.fold(0.dp) { total, width -> total + width } +
      AppTheme.spacing.xs * (widths.size - 1).coerceAtLeast(0)
  if (allWidth <= available) return ActionSplit(visible = actions, hidden = emptyList())
  val budget = (available - overflowReserve).coerceAtLeast(0.dp)
  var used = 0.dp
  val chosen = mutableListOf<Int>()
  val candidates =
    actions.indices
      .filter { actions[it].keepPriority != PRIORITY_EARLY_FINISH }
      .sortedWith(compareByDescending { actions[it].keepPriority })
  for (index in candidates) {
    val width = if (actions[index].allowWrap) widths[index].coerceAtMost(budget) else widths[index]
    val addition = width + if (chosen.isEmpty()) 0.dp else AppTheme.spacing.xs
    if (used + addition <= budget) {
      used += addition
      chosen += index
    }
  }
  val visibleIndices = chosen.sorted()
  return ActionSplit(
    visible = visibleIndices.map { actions[it] },
    hidden =
      actions.indices
        .filterNot(visibleIndices::contains)
        .sortedBy { actions[it].keepPriority }
        .map { actions[it] },
  )
}

@Composable
private fun RunToolbarControls(
  timerAvailable: Boolean,
  startLabel: String,
  running: Boolean,
  onStartPause: () -> Unit,
  visibleActions: List<RunAction>,
  hiddenActions: List<RunAction>,
  menuExpanded: Boolean,
  onMenuChange: (Boolean) -> Unit,
) {
  val overflowLabel = stringResource(R.string.run_menu)
  Row(
    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (timerAvailable) {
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
    // A wrapping action is measured after the fixed-size controls, so it cannot squeeze the menu
    // button below its touch target; it wraps to as many lines as its label needs instead.
    visibleActions.forEach { action ->
      ToolbarAction(action, if (action.allowWrap) Modifier.weight(1f, fill = false) else Modifier)
    }
    if (hiddenActions.isNotEmpty()) {
      Box {
        IconButton(
          onClick = { onMenuChange(true) },
          modifier =
            Modifier.size(AppTheme.sizes.touchTarget).testTag(RUN_TOOLBAR_OVERFLOW_TAG).semantics {
              contentDescription = overflowLabel
            },
        ) {
          Icon(Icons.Default.MoreVert, contentDescription = null)
        }
        DropdownMenu(expanded = menuExpanded, onDismissRequest = { onMenuChange(false) }) {
          hiddenActions.forEach { action ->
            DropdownMenuItem(
              text = { Text(action.label) },
              onClick = {
                onMenuChange(false)
                action.onClick()
              },
              enabled = action.enabled,
              modifier = Modifier.testTag(RUN_TOOLBAR_OVERFLOW_ITEM_TAG),
            )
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

/**
 * A one-line action is a pill. A wrapped one is taller, and the corners of a pill would grow with
 * it and cut into the first and the last line, so they stay as round as those of a one-line action.
 */
internal val ToolbarActionShape: Shape =
  RoundedCornerShape(
    object : CornerSize {
      override fun toPx(shapeSize: Size, density: Density): Float =
        with(density) {
          val oneLine = AppTheme.sizes.touchTarget.toPx()
          val wrapped = shapeSize.minDimension > oneLine + AppTheme.spacing.xs.toPx()
          (if (wrapped) oneLine else shapeSize.minDimension) / 2
        }
    },
  )

@Composable
private fun ToolbarAction(action: RunAction, modifier: Modifier = Modifier) {
  var wrapped by remember(action.label) { mutableStateOf(false) }
  FilledTonalButton(
    onClick = action.onClick,
    enabled = action.enabled,
    shape = ToolbarActionShape,
    contentPadding = PaddingValues(horizontal = AppTheme.spacing.s, vertical = AppTheme.spacing.xs),
    modifier = modifier.heightIn(min = AppTheme.sizes.touchTarget).testTag(RUN_TOOLBAR_ACTION_TAG),
  ) {
    Text(
      text = action.label,
      style = MaterialTheme.typography.labelLarge,
      // Wrapped lines need their own centering: their text takes the full width of the button. The
      // platform centers to whole pixels, so a one-line label keeps the default and never moves.
      textAlign = if (wrapped) TextAlign.Center else null,
      onTextLayout = { wrapped = it.lineCount > 1 },
      // The mandatory last-block action must stay readable in full: it wraps to as many lines as
      // its width needs and the toolbar grows in height instead of clipping the label.
      maxLines = if (action.allowWrap) Int.MAX_VALUE else 1,
    )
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
