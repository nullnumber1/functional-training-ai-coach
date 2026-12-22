package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.ui.R as CoreUiR
import com.nullnumber1.aifit.core.ui.component.AppIcons
import com.nullnumber1.aifit.core.ui.component.BadgeTone
import com.nullnumber1.aifit.core.ui.component.DoseChipRow
import com.nullnumber1.aifit.core.ui.component.HeroCard
import com.nullnumber1.aifit.core.ui.component.LOW_WINDOW_HEIGHT_DP
import com.nullnumber1.aifit.core.ui.component.StatusBadge
import com.nullnumber1.aifit.core.ui.component.TonalBackground
import com.nullnumber1.aifit.core.ui.component.breakableAfterHyphens
import com.nullnumber1.aifit.core.ui.component.destructiveDialogButtonColors
import com.nullnumber1.aifit.core.ui.component.doseChipRowMinWidth
import com.nullnumber1.aifit.core.ui.component.fadeOverflowToColor
import com.nullnumber1.aifit.core.ui.label.doseParts
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.core.ui.label.timerParts
import com.nullnumber1.aifit.core.ui.label.workoutTitle
import com.nullnumber1.aifit.core.ui.motion.sharedTitle
import com.nullnumber1.aifit.core.ui.motion.workoutTitleKey
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.TRACK_ALPHA
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.model.BlockUi
import com.nullnumber1.aifit.features.workout.model.ItemUi
import com.nullnumber1.aifit.features.workout.run.vm.RunHeroMapping
import kotlin.time.Duration.Companion.seconds

/**
 * At the default font scale the translated Next control leaves the rest bar enough width in a
 * compact row. Any enlargement crowds that row, so the toolbar takes the smaller share and the Skip
 * label wraps between words instead of breaking inside one.
 */
private const val DEFAULT_FONT_SCALE = 1f

private const val BOTH_SIDES = 2

private val WORD_SEPARATOR = Regex("\\s+")

/** Test hook: locates the floating toolbar when asserting bottom clearance. */
internal const val RUN_TOOLBAR_TAG = "run_toolbar"

/** Test hook: locates the hero ring when checking which rest presentation a block uses. */
internal const val RUN_TIMER_RING_TAG = "run_timer_ring"

internal const val RUN_BLOCK_SEGMENTS_TAG = "run_block_segments"

/** Test hooks: locate a segment's track and fill so a test can measure the filled fraction. */
internal const val RUN_BLOCK_SEGMENT_TRACK_TAG = "run_block_segment_track_"

internal const val RUN_BLOCK_SEGMENT_FILL_TAG = "run_block_segment_fill_"

/** Test hook: locates the whole bottom controls column when measuring its height. */
internal const val RUN_BOTTOM_CONTROLS_TAG = "run_bottom_controls"

/** Test hook: locates the vertical scroll viewport, separate from the hero's horizontal pager. */
internal const val RUN_SCROLL_VIEW_TAG = "run_scroll_view"

/** Stateless F7 screen: loading and error presentations, or the ready workout run. */
@Composable
fun WorkoutRunScreen(
  state: RunScreenState,
  onStartPause: () -> Unit,
  onNextBlock: () -> Unit,
  onRoundTap: () -> Unit,
  onFinish: () -> Unit,
  onItemClick: (Int) -> Unit,
  onAdjust: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
  onRest: () -> Unit = {},
  onSkipRest: () -> Unit = {},
  onPositionClick: (Int) -> Unit = onItemClick,
  onTechnique: () -> Unit = {},
  logContent: @Composable () -> Unit = {},
  onRestart: () -> Unit = {},
  onCancelWorkout: () -> Unit = {},
  onExerciseShown: (Int) -> Boolean = { true },
  workoutId: String = "",
) {
  when (state) {
    RunScreenState.Loading -> RunLoading(modifier)
    is RunScreenState.Error -> RunError(state.message, onBack, modifier)
    is RunScreenState.Ready ->
      WorkoutRunScreenContent(
        state.run,
        onStartPause,
        onNextBlock,
        onRoundTap,
        onFinish,
        onItemClick,
        onAdjust,
        modifier,
        onPositionClick,
        onTechnique,
        logContent,
        onRestart = onRestart,
        onCancelWorkout = onCancelWorkout,
        onRest = onRest,
        onSkipRest = onSkipRest,
        onExerciseShown = onExerciseShown,
        workoutId = workoutId,
      )
  }
}

@Composable
private fun RunLoading(modifier: Modifier = Modifier) {
  val label = stringResource(R.string.run_loading)
  TonalBackground(modifier.fillMaxSize()) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      LoadingIndicator(Modifier.semantics { contentDescription = label })
    }
  }
}

@Composable
private fun RunError(message: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
  TonalBackground(modifier.fillMaxSize()) {
    Column(
      Modifier.fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(AppTheme.spacing.l),
      verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m, Alignment.CenterVertically),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(message, style = MaterialTheme.typography.bodyLarge)
      Button(
        onClick = onBack,
        modifier = Modifier.heightIn(min = AppTheme.sizes.touchTarget),
      ) {
        Text(stringResource(R.string.run_back))
      }
    }
  }
}

/** Implementation with test hooks for text clipping. The layout callbacks are no-ops in the app. */
@Composable
internal fun WorkoutRunScreenContent(
  state: RunUiState,
  onStartPause: () -> Unit,
  onNextBlock: () -> Unit,
  onRoundTap: () -> Unit,
  onFinish: () -> Unit,
  onItemClick: (Int) -> Unit,
  onAdjust: () -> Unit,
  modifier: Modifier = Modifier,
  onPositionClick: (Int) -> Unit = onItemClick,
  onTechnique: () -> Unit = {},
  logContent: @Composable () -> Unit = {},
  onRestart: () -> Unit = {},
  onCancelWorkout: () -> Unit = {},
  onRest: () -> Unit = {},
  onSkipRest: () -> Unit = {},
  onTitleLayout: (TextLayoutResult) -> Unit = {},
  onExerciseLayout: (TextLayoutResult) -> Unit = {},
  /** Test hook: owns the scroll position so a test can scroll to a known offset. */
  scrollState: ScrollState = rememberScrollState(),
  /** Test hook: reports the bottom padding applied to the scroll viewport. */
  onViewportBottomPadding: (Dp) -> Unit = {},
  workoutId: String = "",
  /** Test hook: reports the rest bar clock layout so a test can catch a clipped clock. */
  onClockLayout: (TextLayoutResult) -> Unit = {},
  onExerciseShown: (Int) -> Boolean = { true },
) {
  KeepScreenOn()
  // Full bottom space the rest bar and the toolbar occupy together, including their padding and
  // the navigation inset. It follows the controls as they disappear: a hidden rest bar must not
  // leave a permanent empty band at the end of the plan list. It is saved with the scroll position:
  // a restored screen that starts with a smaller space has a shorter scroll range and would cut a
  // position near the end of the plan.
  val restBarVisible = state.timer?.phase == RunPhase.Rest && !blockHasOwnTimer(state.block.format)
  val initialSpace = AppTheme.sizes.primaryAction.value
  var toolbarSpaceDp by rememberSaveable { mutableFloatStateOf(initialSpace) }
  val toolbarSpace = toolbarSpaceDp.dp
  onViewportBottomPadding(toolbarSpace)
  val density = LocalDensity.current
  PhaseBackground(state.timer?.phase ?: RunPhase.Ready, modifier.fillMaxSize()) { background ->
    BoxWithConstraints(Modifier.fillMaxSize()) {
      // A short window (split screen) must not spend a third of its height on stacked controls.
      // BoxWithConstraints reports the window height in dp, which is what the breakpoint describes.
      val compact = maxHeight.value < LOW_WINDOW_HEIGHT_DP
      val clockPlace = runClockPlace(maxWidth, maxHeight, state)
      val statusBar = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
      // At an enlarged font the translated Next block label takes most of a narrow row, leaving
      // the rest bar no room for its Skip control. The bar then gets a row of its own above the
      // toolbar, so every toolbar action stays visible; the default font keeps one row.
      val stackRestBar = compact && density.fontScale > DEFAULT_FONT_SCALE
      // A resize changes the controls height for good; remembering the layout mode lets the
      // reservation follow it even while the Rest bar is visible and animating. It is unknown until
      // the first measurement, so a space saved in another window never outlives that measurement.
      var lastCompact by remember { mutableStateOf<Boolean?>(null) }
      // The status bar inset belongs to the scroll viewport, not to the scrolling content: padding
      // inside the scroll would scroll away and let exercise names overlap the clock and icons.
      // The bottom controls are kept out of the viewport the same way, so list text is never drawn
      // under the Rest button or the toolbar. Clipping the viewport keeps the phase background
      // full-bleed while hiding scrolled content outside it on every background colour.
      Row(
        Modifier.fillMaxSize()
          .windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
          )
          .padding(bottom = toolbarSpace),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (clockPlace == RunClockPlace.Beside) {
          HeroTimerRing(
            state,
            Modifier.padding(start = AppTheme.spacing.l)
              .padding(vertical = AppTheme.spacing.s)
              .fitClock(AppTheme.sizes.timerRing),
          )
        }
        Column(
          Modifier.weight(1f)
            .fillMaxHeight()
            .clipToBounds()
            // Between the clip and the scroll: the fades lie inside the visible edges.
            .fadeOverflowToColor(scrollState.canScrollBackward, background, fromTop = true)
            .fadeOverflowToColor(scrollState.canScrollForward, background)
            .verticalScroll(scrollState)
            .testTag(RUN_SCROLL_VIEW_TAG)
            .padding(horizontal = AppTheme.spacing.l)
            .padding(top = AppTheme.spacing.m)
            .padding(bottom = AppTheme.spacing.l),
          verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.l),
        ) {
          if (clockPlace == RunClockPlace.UnderHeader) {
            // The clock ends above the last strip of the viewport, where the next content shows.
            val edges = AppTheme.spacing.m + AppTheme.spacing.xl
            HeaderWithClock(
              height = this@BoxWithConstraints.maxHeight - statusBar - toolbarSpace - edges,
              header = { RunHeader(state, onAdjust, onRestart, onCancelWorkout) },
              clock = { HeroTimerRing(state, Modifier.fitClock(AppTheme.sizes.timerRing)) },
            )
          } else {
            RunHeader(state, onAdjust, onRestart, onCancelWorkout)
          }
          BlockProgress(
            state.blockIndex,
            state.blockCount,
            state.block.format,
            state.timer?.progress,
            state.remainingMinutes,
          )
          CurrentBlockHero(
            state,
            onItemClick,
            onTechnique,
            onTitleLayout,
            onExerciseLayout,
            workoutId,
            onExerciseShown,
            showClock = clockPlace == RunClockPlace.Card,
          )
          // The plan list passed by the host is the only exercise list on the run screen: a second
          // "Exercises" island would show the same names a second time (#233).
          logContent()
        }
      }
      // The same horizontal safe area as the scrolling column: in landscape the camera cutout and
      // a side navigation bar must not be covered by the floating controls. The measured height
      // reserves the viewport space in both layouts, so a resize never leaves an empty band.
      val bottomControls =
        Modifier.align(Alignment.BottomCenter)
          .fillMaxWidth()
          .testTag(RUN_BOTTOM_CONTROLS_TAG)
          // Outside every inset below, so the space of the navigation bar is always counted.
          .onSizeChanged { size ->
            val measured = with(density) { size.height.toDp().value }
            if (compact != lastCompact) {
              // Split-screen resize: one row replaces two, or the reverse. Follow the new height
              // instead of keeping the old, larger band above the controls.
              lastCompact = compact
              toolbarSpaceDp = measured
            } else if (!restBarVisible || measured > toolbarSpaceDp) {
              // The rest bar animates in from zero height. Following that transient shrink would
              // reduce the scroll range and jump the list under the user's finger, so keep the
              // larger reservation while it is entering. When it hides, follow the current height.
              toolbarSpaceDp = measured
            }
          }
          .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
          // In a row the navigation bar sits below both controls. Inset the whole row so neither
          // child is centered against the taller, inset-bearing toolbar or drawn into that band.
          .then(
            if (compact) {
              Modifier.windowInsetsPadding(
                WindowInsets.navigationBars.only(WindowInsetsSides.Bottom),
              )
            } else {
              Modifier
            },
          )
      if (compact) {
        // A short row uses tight side insets so a long translated Rest label still fits beside
        // the toolbar at double font; the toolbar keeps its actions instead of moving them all
        // into the overflow menu.
        val restBar: @Composable (Modifier) -> Unit = { barModifier ->
          RestBar(
            timer = state.timer,
            visible = restBarVisible,
            modifier = barModifier,
            onClockLayout = onClockLayout,
            compact = true,
            onSkipRest = onSkipRest,
          )
        }
        Column(bottomControls) {
          if (stackRestBar)
            restBar(Modifier.fillMaxWidth().padding(horizontal = AppTheme.spacing.xs))
          Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(Modifier.weight(1f).padding(horizontal = AppTheme.spacing.xs)) {
              // The bar is declared first: when rest ends it keeps fading out while the button
              // reappears, and the opaque button must sit above that transient exit animation.
              if (!stackRestBar) restBar(Modifier.fillMaxWidth())
              RestButton(
                restSec = state.restSec,
                resting = state.timer?.phase == RunPhase.Rest,
                onClick = onRest,
                modifier = Modifier.fillMaxWidth(),
                compact = true,
              )
            }
            RunToolbar(
              state,
              onStartPause,
              onNextBlock,
              onRoundTap,
              onFinish,
              // Horizontal safe area and the bottom navigation inset come from the container.
              Modifier.testTag(RUN_TOOLBAR_TAG).padding(AppTheme.spacing.xs),
              fillWidth = false,
            )
          }
        }
      } else {
        Column(bottomControls, horizontalAlignment = Alignment.CenterHorizontally) {
          RestButton(
            restSec = state.restSec,
            resting = state.timer?.phase == RunPhase.Rest,
            onClick = onRest,
            modifier = Modifier.fillMaxWidth().padding(horizontal = AppTheme.spacing.l),
          )
          RestBar(
            timer = state.timer,
            visible = restBarVisible,
            modifier = Modifier.fillMaxWidth().padding(horizontal = AppTheme.spacing.l),
            onClockLayout = onClockLayout,
            onSkipRest = onSkipRest,
          )
          RunToolbar(
            state,
            onStartPause,
            onNextBlock,
            onRoundTap,
            onFinish,
            Modifier.testTag(RUN_TOOLBAR_TAG)
              .padding(horizontal = AppTheme.spacing.l)
              // Horizontal insets already come from the bottom controls container; keep only the
              // bottom inset here so a side navigation bar does not inset the toolbar twice.
              .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
              .padding(vertical = AppTheme.spacing.m),
          )
        }
      }
    }
  }
}

/** Which destructive action is awaiting confirmation in the run header. */
private enum class RunConfirmation {
  Restart,
  Cancel,
}

@Composable
private fun RunHeader(
  state: RunUiState,
  onAdjust: () -> Unit,
  onRestart: () -> Unit,
  onCancelWorkout: () -> Unit,
) {
  var menuExpanded by remember { mutableStateOf(false) }
  var confirmation by remember { mutableStateOf<RunConfirmation?>(null) }
  Row(
    Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(
      Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xxs),
    ) {
      Text(
        stringResource(state.block.kind.labelRes()),
        style = MaterialTheme.typography.titleLarge,
        maxLines = 2,
        modifier = Modifier.semantics { heading() },
      )
    }
    IconButton(onAdjust, Modifier.size(AppTheme.sizes.touchTarget)) {
      Icon(Icons.Default.Edit, stringResource(R.string.run_adjust))
    }
    Box {
      IconButton(
        onClick = { menuExpanded = true },
        modifier = Modifier.size(AppTheme.sizes.touchTarget),
      ) {
        Icon(Icons.Default.MoreVert, stringResource(R.string.run_menu))
      }
      DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
        DropdownMenuItem(
          text = { Text(stringResource(R.string.run_restart)) },
          onClick = {
            menuExpanded = false
            confirmation = RunConfirmation.Restart
          },
        )
        DropdownMenuItem(
          text = { Text(stringResource(R.string.run_cancel_workout)) },
          onClick = {
            menuExpanded = false
            confirmation = RunConfirmation.Cancel
          },
        )
      }
    }
  }
  confirmation?.let { chosen ->
    RunConfirmationDialog(
      title =
        stringResource(
          if (chosen == RunConfirmation.Restart) R.string.run_restart_title
          else R.string.run_cancel_title,
        ),
      body =
        stringResource(
          if (chosen == RunConfirmation.Restart) R.string.run_restart_body
          else R.string.run_cancel_body,
        ),
      confirmLabel =
        stringResource(
          if (chosen == RunConfirmation.Restart) R.string.run_restart_confirm
          else R.string.run_cancel_confirm,
        ),
      onConfirm = {
        confirmation = null
        if (chosen == RunConfirmation.Restart) onRestart() else onCancelWorkout()
      },
      onDismiss = { confirmation = null },
    )
  }
}

/** Confirmation for a destructive run action, using the standard M3 dialog button slots. */
@Composable
internal fun RunConfirmationDialog(
  title: String,
  body: String,
  confirmLabel: String,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = destructiveDialogButtonColors()
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = { Text(body) },
    confirmButton = {
      TextButton(onClick = onConfirm, colors = colors.confirm) { Text(confirmLabel) }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, colors = colors.dismiss) {
        Text(stringResource(R.string.run_keep_workout))
      }
    },
  )
}

/**
 * Visual content of [RunConfirmationDialog] with the same slots and end-aligned flow row. Roborazzi
 * captures one composition root, so a dialog window cannot be screened directly; this mirrors its
 * layout for the preview and screenshot tests.
 */
@Composable
internal fun RunConfirmationDialogContent(
  title: String,
  body: String,
  confirmLabel: String,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = destructiveDialogButtonColors()
  Column(
    modifier.fillMaxWidth().padding(AppTheme.spacing.l),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
  ) {
    Text(title, style = MaterialTheme.typography.headlineSmall)
    Text(body, style = MaterialTheme.typography.bodyMedium)
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s, Alignment.End),
      verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
    ) {
      TextButton(onClick = onDismiss, colors = colors.dismiss) {
        Text(stringResource(R.string.run_keep_workout))
      }
      TextButton(onClick = onConfirm, colors = colors.confirm) { Text(confirmLabel) }
    }
  }
}

/**
 * Fraction of the current block's segment. A block with a clock of its own fills by that clock's
 * progress. A block without one (Sets, Flow) stays whole even while its rest timer runs, because
 * that rest belongs to the block between sets and is reported separately by the rest bar, not by
 * the block stepper.
 */
internal fun blockSegmentProgress(format: BlockFormat, timerProgress: Float?): Float =
  if (blockHasOwnTimer(format)) (timerProgress ?: 1f).coerceIn(0f, 1f) else 1f

/**
 * Segments sit on the phase background, so they follow [LocalContentColor]: done blocks are opaque,
 * upcoming ones are a [TRACK_ALPHA] track, and the current one fills its track by
 * [blockSegmentProgress]. The captions share that on-color and wrap at large fonts.
 */
@Composable
private fun BlockProgress(
  index: Int,
  count: Int,
  format: BlockFormat,
  timerProgress: Float?,
  remainingMinutes: Int?,
) {
  val currentFraction = blockSegmentProgress(format, timerProgress)
  val filled = LocalContentColor.current
  val track = filled.copy(alpha = TRACK_ALPHA)
  val shape = MaterialTheme.shapes.small
  Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xxs)) {
    Row(
      Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
      verticalAlignment = Alignment.Bottom,
    ) {
      Text(
        stringResource(R.string.run_block_position, index + 1, count),
        style = MaterialTheme.typography.labelMedium,
        color = filled,
        modifier = Modifier.weight(1f),
      )
      if (remainingMinutes != null) {
        Text(
          pluralStringResource(R.plurals.run_minutes_left, remainingMinutes, remainingMinutes),
          style = MaterialTheme.typography.labelMedium,
          color = filled,
          textAlign = TextAlign.End,
          modifier = Modifier.weight(1f),
        )
      }
    }
    Row(
      Modifier.fillMaxWidth().height(AppTheme.spacing.xs).testTag(RUN_BLOCK_SEGMENTS_TAG),
      horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xxs),
    ) {
      repeat(count) { position ->
        val fraction =
          when {
            position < index -> 1f
            position == index -> currentFraction
            else -> 0f
          }
        Box(
          Modifier.weight(1f)
            .fillMaxHeight()
            .clip(shape)
            .background(track)
            .testTag("$RUN_BLOCK_SEGMENT_TRACK_TAG$position"),
        ) {
          if (fraction > 0f) {
            Box(
              Modifier.fillMaxHeight()
                .fillMaxWidth(fraction)
                .background(filled)
                .testTag("$RUN_BLOCK_SEGMENT_FILL_TAG$position"),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun CurrentBlockHero(
  state: RunUiState,
  onItemClick: (Int) -> Unit,
  onTechnique: () -> Unit,
  onTitleLayout: (TextLayoutResult) -> Unit,
  onExerciseLayout: (TextLayoutResult) -> Unit,
  workoutId: String,
  onExerciseShown: (Int) -> Boolean,
  showClock: Boolean,
) {
  val density = LocalDensity.current
  val nameStyle = MaterialTheme.typography.titleMedium
  val textMeasurer = rememberTextMeasurer()
  // A block without a known current exercise draws no card, so its name must not drive the
  // compact layout either: a long first name would otherwise narrow a card that has no name.
  val showExercise = RunHeroMapping.heroShowsExercise(state.block)
  val currentItem = currentBlockItem(state).takeIf { showExercise }
  val widestWord =
    remember(currentItem?.name, nameStyle, textMeasurer) {
      widestWordWidthPx(currentItem?.name, nameStyle, textMeasurer)
    }
  val techniqueWidth =
    if (hasExerciseTechnique(currentItem, state.techniqueAvailable)) {
      AppTheme.sizes.touchTarget + AppTheme.spacing.m
    } else {
      0.dp
    }
  val baseInsets = (AppTheme.spacing.xl + AppTheme.spacing.xl + AppTheme.spacing.l) * BOTH_SIDES
  // A dose chip below the name must keep its widest word whole too (#440).
  val widestDoseWord = doseChipRowMinWidth(currentItem?.let { doseParts(it.item) }.orEmpty())
  val widestWordDp = maxOf(with(density) { widestWord.toDp() }, widestDoseWord)
  val tolerance = AppTheme.spacing.xxs
  BoxWithConstraints(Modifier.fillMaxWidth()) {
    // Nested card, pager peek and row insets can leave a narrow screen too tight for a long
    // Russian word at large font. Reclaim the peek and card side insets for the exercise pager
    // alone so the header and ring keep their exact spacing while the name stays whole.
    val compactExercise =
      showExercise &&
        needsCompactExercise(widestWordDp, maxWidth, baseInsets + techniqueWidth, tolerance)
    val innerPadding = if (compactExercise) AppTheme.spacing.l else 0.dp
    val cardPadding = if (compactExercise) AppTheme.spacing.s else AppTheme.spacing.xl
    HeroCard(horizontalPadding = cardPadding) {
      HeroBlockHeader(state, workoutId, onTitleLayout, Modifier.padding(horizontal = innerPadding))
      if (showClock) {
        HeroTimerRing(
          state,
          Modifier.align(Alignment.CenterHorizontally).padding(horizontal = innerPadding),
        )
      }
      if (showExercise) {
        ExercisePager(
          items = state.block.items,
          currentIndex = state.itemIndex ?: 0,
          techniqueAvailable = state.techniqueAvailable,
          pagingEnabled = state.block.format != BlockFormat.Emom && !state.isFinished,
          blockKey = state.blockIndex,
          onPageChanged = onExerciseShown,
          onClick = onItemClick,
          onTechnique = onTechnique,
          onNameLayout = onExerciseLayout,
          compact = compactExercise,
        )
      }
    }
  }
}

private fun currentBlockItem(state: RunUiState): ItemUi? {
  val items = state.block.items
  return if (items.isEmpty()) null else items[(state.itemIndex ?: 0).coerceIn(items.indices)]
}

private fun widestWordWidthPx(text: String?, style: TextStyle, measurer: TextMeasurer): Int =
  text
    ?.split(WORD_SEPARATOR)
    ?.filter { it.isNotEmpty() }
    ?.maxOfOrNull { word -> measurer.measure(word, style).size.width } ?: 0

private fun hasExerciseTechnique(item: ItemUi?, techniqueAvailable: Boolean): Boolean =
  item != null && techniqueAvailable && !item.suggestion

private fun needsCompactExercise(
  widestWordDp: Dp,
  maxWidth: Dp,
  reservedWidth: Dp,
  tolerance: Dp,
): Boolean = widestWordDp > 0.dp && widestWordDp > maxWidth - reservedWidth - tolerance

@Composable
private fun HeroBlockHeader(
  state: RunUiState,
  workoutId: String,
  onTitleLayout: (TextLayoutResult) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
    if (!state.isFinished) {
      StatusBadge(
        stringResource(R.string.run_in_progress),
        BadgeTone.Primary,
        icon = Icons.Default.PlayArrow,
        wrapLabel = true,
      )
    }
    Text(
      workoutTitle(state.title, state.isRunSession).breakableAfterHyphens(),
      style = MaterialTheme.typography.headlineSmallEmphasized,
      onTextLayout = onTitleLayout,
      modifier = Modifier.sharedTitle(workoutTitleKey(workoutId)),
    )
    val timerParameters = timerParts(state.block.format, state.block.timer)
    if (timerParameters.isNotEmpty()) DoseChipRow(timerParameters)
  }
}

@Composable
internal fun CurrentExercise(
  item: ItemUi,
  techniqueAvailable: Boolean,
  onClick: (Int) -> Unit,
  onTechnique: () -> Unit,
  onNameLayout: (TextLayoutResult) -> Unit,
  modifier: Modifier = Modifier,
  compact: Boolean = false,
) {
  Surface(
    modifier = modifier,
    color = MaterialTheme.colorScheme.primary,
    contentColor = MaterialTheme.colorScheme.onPrimary,
    shape = MaterialTheme.shapes.large,
  ) {
    val showTechnique = techniqueAvailable && !item.suggestion
    if (compact) {
      Column(
        Modifier.fillMaxWidth()
          .heightIn(min = AppTheme.sizes.touchTarget)
          .padding(horizontal = AppTheme.spacing.s, vertical = AppTheme.spacing.m),
        verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
      ) {
        CurrentExerciseDetails(item, onClick, onNameLayout, Modifier.fillMaxWidth())
        if (showTechnique) {
          IconButton(
            onClick = onTechnique,
            modifier = Modifier.align(Alignment.End).size(AppTheme.sizes.touchTarget),
          ) {
            Icon(AppIcons.Info, stringResource(CoreUiR.string.technique_open, item.name))
          }
        }
      }
    } else {
      Row(
        Modifier.fillMaxWidth()
          .heightIn(min = AppTheme.sizes.touchTarget)
          .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.m),
        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        // The text area keeps the row tap; the technique button is a separate, non-overlapping
        // target.
        CurrentExerciseDetails(item, onClick, onNameLayout, Modifier.weight(1f))
        if (showTechnique) {
          // IconButton has a transparent container and inherits the row's onPrimary content color.
          IconButton(onClick = onTechnique, modifier = Modifier.size(AppTheme.sizes.touchTarget)) {
            Icon(AppIcons.Info, stringResource(CoreUiR.string.technique_open, item.name))
          }
        }
      }
    }
  }
}

@Composable
private fun CurrentExerciseDetails(
  item: ItemUi,
  onClick: (Int) -> Unit,
  onNameLayout: (TextLayoutResult) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier.clickable { onClick(item.index) },
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
  ) {
    Text(item.name, style = MaterialTheme.typography.titleMedium, onTextLayout = onNameLayout)
    if (item.nameEnglish != null) {
      Text(
        item.nameEnglish.orEmpty(),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onPrimary,
      )
    }
    DoseChipRow(doseParts(item.item))
  }
}

@Composable
internal fun phaseLabel(phase: RunPhase): String =
  stringResource(
    when (phase) {
      RunPhase.Ready -> R.string.run_phase_ready
      RunPhase.Countdown -> R.string.run_phase_countdown
      RunPhase.Work -> R.string.run_phase_work
      RunPhase.Rest -> R.string.run_phase_rest
      RunPhase.Finished -> R.string.run_phase_finished
    },
  )

private const val SAMPLE_BLOCK_INDEX = 1
private const val SAMPLE_BLOCK_COUNT = 4
private const val SAMPLE_SETS = 3
private const val SAMPLE_REPS = 8
private const val SAMPLE_REPS_MORE = 10
private const val SAMPLE_KG = 60.0
private const val SAMPLE_REMAINING = 45
private const val SAMPLE_REST_REMAINING = 75
private const val SAMPLE_REST_SEC = 90
private const val SAMPLE_REMAINING_MINUTES = 18
private const val SAMPLE_PROGRESS = 0.6f
private const val SAMPLE_ROUND = 3
private const val SAMPLE_ROUNDS = 8
private const val AMRAP_REMAINING = 120
private const val AMRAP_PROGRESS = 0.5f
private const val AMRAP_ROUNDS = 5

internal fun sampleBlock(): BlockUi =
  BlockUi(
    SAMPLE_BLOCK_INDEX,
    BlockKind.Strength,
    BlockFormat.Sets,
    TimerSpec(null, null, null, null, null, null),
    listOf(
      ItemUi(
        0,
        "Back squat",
        Item(
          "squat",
          null,
          SAMPLE_SETS,
          SAMPLE_REPS,
          null,
          null,
          null,
          Load(SAMPLE_KG, null, null),
          SAMPLE_REST_SEC,
          null,
        ),
        false,
      ),
      ItemUi(
        SAMPLE_BLOCK_INDEX,
        "Romanian deadlift",
        Item("rdl", null, SAMPLE_SETS, SAMPLE_REPS_MORE, null, null, null, null, null, null),
        false,
      ),
    ),
    null,
    false,
    false,
  )

internal fun sampleRunState(
  phase: RunPhase = RunPhase.Work,
  withTimer: Boolean = true,
  timerAvailable: Boolean = withTimer,
): RunUiState =
  RunUiState(
    "Full body strength",
    SAMPLE_BLOCK_INDEX,
    SAMPLE_BLOCK_COUNT,
    sampleBlock(),
    if (withTimer) {
      TimerUi(phase, SAMPLE_REMAINING.seconds, SAMPLE_PROGRESS, SAMPLE_ROUND, SAMPLE_ROUNDS, false)
    } else {
      null
    },
    SAMPLE_REMAINING_MINUTES,
    timerAvailable,
    0,
    false,
    false,
    false,
    false,
    null,
    false,
    SAMPLE_REST_SEC,
  )

/** Strength block (Sets) resting after a set: 75 s left, shown as a bar instead of a ring. */
internal fun sampleRestState(): RunUiState =
  sampleRunState(withTimer = false)
    .copy(
      timer =
        TimerUi(RunPhase.Rest, SAMPLE_REST_REMAINING.seconds, SAMPLE_PROGRESS, null, null, false),
    )

internal fun sampleAmrapState(): RunUiState =
  sampleRunState()
    .copy(
      block = sampleBlock().copy(kind = BlockKind.Metcon, format = BlockFormat.Amrap),
      restSec = null,
      timer =
        TimerUi(RunPhase.Work, AMRAP_REMAINING.seconds, AMRAP_PROGRESS, AMRAP_ROUNDS, null, false),
      roundsCounted = AMRAP_ROUNDS,
      canCountRounds = true,
    )

@Preview(name = "Restart confirmation")
@Composable
private fun RestartConfirmationPreview() {
  AppTheme {
    Surface(Modifier.fillMaxWidth()) {
      RunConfirmationDialogContent(
        title = stringResource(R.string.run_restart_title),
        body = stringResource(R.string.run_restart_body),
        confirmLabel = stringResource(R.string.run_restart_confirm),
        onConfirm = {},
        onDismiss = {},
      )
    }
  }
}

@Preview(name = "Current exercise with technique")
@Composable
private fun CurrentExerciseTechniquePreview() {
  AppTheme {
    Surface { CurrentExercise(sampleBlock().items[0], true, {}, {}, {}) }
  }
}

@Preview
@Composable
private fun StatePreview(state: RunUiState? = null) {
  AppTheme {
    WorkoutRunScreen(
      RunScreenState.Ready(state ?: sampleRunState()),
      {},
      {},
      {},
      {},
      {},
      {},
      {},
    )
  }
}

@Preview(name = "Loading")
@Composable
private fun LoadingRunPreview() {
  AppTheme {
    WorkoutRunScreen(RunScreenState.Loading, {}, {}, {}, {}, {}, {}, {})
  }
}

@Preview(name = "Error")
@Composable
private fun ErrorRunPreview() {
  AppTheme {
    WorkoutRunScreen(
      RunScreenState.Error("Workout could not be loaded"),
      {},
      {},
      {},
      {},
      {},
      {},
      {},
    )
  }
}

@Preview(name = "Ready, current position")
@Composable
private fun CurrentPositionRunPreview() {
  StatePreview(sampleRunState().copy(itemIndex = SAMPLE_BLOCK_INDEX))
}

@Preview(name = "Countdown")
@Composable
private fun CountdownRunPreview() {
  StatePreview(sampleRunState(RunPhase.Countdown))
}

@Preview(name = "Work")
@Composable
private fun WorkRunPreview() {
  StatePreview(sampleRunState(RunPhase.Work))
}

@Preview(name = "Rest")
@Composable
private fun RestRunPreview() {
  StatePreview(sampleRunState(RunPhase.Rest))
}

@Preview(name = "Finished")
@Composable
private fun FinishedRunPreview() {
  StatePreview(sampleRunState(RunPhase.Finished))
}

@Preview(name = "Ready, strength block")
@Composable
private fun ReadyStrengthRunPreview() {
  StatePreview(sampleRunState(withTimer = false))
}

@Preview(name = "AMRAP with round counter")
@Composable
private fun AmrapRunPreview() {
  StatePreview(sampleAmrapState())
}
