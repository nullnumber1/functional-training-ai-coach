package com.nullnumber1.aifit.features.checkin.today

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.R as CoreR
import com.nullnumber1.aifit.core.ui.component.AppIcons
import com.nullnumber1.aifit.core.ui.component.AppModalBottomSheet
import com.nullnumber1.aifit.core.ui.component.BadgeTone
import com.nullnumber1.aifit.core.ui.component.BlockKindIcon
import com.nullnumber1.aifit.core.ui.component.BlockSummary
import com.nullnumber1.aifit.core.ui.component.ChoiceButtonGroup
import com.nullnumber1.aifit.core.ui.component.DoseChip
import com.nullnumber1.aifit.core.ui.component.EmptyState
import com.nullnumber1.aifit.core.ui.component.ErrorState
import com.nullnumber1.aifit.core.ui.component.HeroCard
import com.nullnumber1.aifit.core.ui.component.SectionHeader
import com.nullnumber1.aifit.core.ui.component.ShapedIcon
import com.nullnumber1.aifit.core.ui.component.StatTileRow
import com.nullnumber1.aifit.core.ui.component.StatusBadge
import com.nullnumber1.aifit.core.ui.component.TonalBackground
import com.nullnumber1.aifit.core.ui.component.TonalBackgroundGeometry
import com.nullnumber1.aifit.core.ui.component.breakableAfterHyphens
import com.nullnumber1.aifit.core.ui.component.entrance
import com.nullnumber1.aifit.core.ui.component.fadeOverflowToBackground
import com.nullnumber1.aifit.core.ui.component.island.IslandGroup
import com.nullnumber1.aifit.core.ui.component.island.IslandRow
import com.nullnumber1.aifit.core.ui.component.island.islandRowAnchor
import com.nullnumber1.aifit.core.ui.component.rememberTonalBackgroundPainter
import com.nullnumber1.aifit.core.ui.component.shouldTopAlignLeadingIcon
import com.nullnumber1.aifit.core.ui.component.workoutStatParts
import com.nullnumber1.aifit.core.ui.label.DosePart
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.core.ui.label.rememberAppDateFormatter
import com.nullnumber1.aifit.core.ui.label.workoutTitle
import com.nullnumber1.aifit.core.ui.modifier.sheetBottomInset
import com.nullnumber1.aifit.core.ui.motion.sharedTitle
import com.nullnumber1.aifit.core.ui.motion.workoutTitleKey
import com.nullnumber1.aifit.core.ui.place.placeDisplayName
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.checkin.R
import com.nullnumber1.aifit.features.checkin.generation.GenerationError
import com.nullnumber1.aifit.features.checkin.generation.GenerationErrorKind
import com.nullnumber1.aifit.features.checkin.generation.GenerationProgress
import com.nullnumber1.aifit.features.checkin.generation.bodyRes
import com.nullnumber1.aifit.features.checkin.generation.needsSettings
import java.time.LocalDate

/**
 * Stateless Today screen: the first thing the owner sees (§1, F9). The host owns the state and
 * handles every callback; generation failures and progress are shared components (F4).
 */
@Composable
fun TodayScreen(
  state: TodayUiState,
  onOpenNext: () -> Unit,
  onCheckin: () -> Unit,
  onGenerateWithoutCheckin: () -> Unit,
  onOpenSettings: () -> Unit,
  onRetry: () -> Unit,
  modifier: Modifier = Modifier,
  onCancel: () -> Unit = {},
  onDismissError: () -> Unit = {},
  onRetryLoad: () -> Unit = {},
  onStartRun: () -> Unit = {},
  onSelectRunPlace: (String) -> Unit = {},
  onConfirmRun: () -> Unit = {},
  onDismissRun: () -> Unit = {},
  onRetryRunPlaces: () -> Unit = {},
  onOpenRunSettings: () -> Unit = {},
  onHeadingLayout: (TextLayoutResult) -> Unit = {},
  onOpenWorkout: () -> Unit = {},
  onOpenBlock: (Int) -> Unit = {},
) {
  var backgroundGeometry by remember {
    mutableStateOf(TonalBackgroundGeometry(Size.Zero, Offset.Zero))
  }
  TonalBackground(
    modifier = modifier.fillMaxSize(),
    onGeometry = { backgroundGeometry = it },
  ) {
    Box(
      modifier =
        Modifier.fillMaxSize()
          .windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
          ),
    ) {
      when (state) {
        TodayUiState.Loading -> LoadingBody()
        TodayUiState.Error ->
          ErrorState(
            title = stringResource(R.string.today_read_error_title),
            body = stringResource(R.string.today_read_error_body),
            onRetry = onRetryLoad,
          )
        TodayUiState.NeedsSetup -> NeedsSetupBody(onOpenSettings)
        is TodayUiState.Ready ->
          ReadyBody(
            state = state,
            onOpenNext = onOpenNext,
            onOpenWorkout = onOpenWorkout,
            onOpenBlock = onOpenBlock,
            onCheckin = onCheckin,
            onGenerateWithoutCheckin = onGenerateWithoutCheckin,
            onOpenSettings = onOpenSettings,
            onRetry = onRetry,
            onCancel = onCancel,
            onDismissError = onDismissError,
            onStartRun = onStartRun,
            runEnabled = state.runAvailable,
            onHeadingLayout = onHeadingLayout,
            backgroundGeometry = backgroundGeometry,
          )
      }
      val runPlaces = (state as? TodayUiState.Ready)?.runPlaces
      if (runPlaces != null) {
        RunPlaceSheet(
          state = runPlaces,
          onSelect = onSelectRunPlace,
          onConfirm = onConfirmRun,
          onDismiss = onDismissRun,
          onRetry = onRetryRunPlaces,
          onOpenSettings = onOpenRunSettings,
        )
      }
    }
  }
}

@Composable
private fun LoadingBody() {
  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    LoadingIndicator()
  }
}

@Composable
private fun NeedsSetupBody(onOpenSettings: () -> Unit) {
  Column(modifier = Modifier.fillMaxSize()) {
    EmptyState(
      title = stringResource(R.string.today_setup_title),
      body = stringResource(R.string.today_setup_body),
      modifier = Modifier.weight(1f),
    )
    TodayActions(
      primaryLabel = stringResource(R.string.today_open_settings),
      onPrimary = onOpenSettings,
    )
  }
}

@Composable
private fun ReadyBody(
  state: TodayUiState.Ready,
  onOpenNext: () -> Unit,
  onOpenWorkout: () -> Unit,
  onOpenBlock: (Int) -> Unit,
  onCheckin: () -> Unit,
  onGenerateWithoutCheckin: () -> Unit,
  onOpenSettings: () -> Unit,
  onRetry: () -> Unit,
  onCancel: () -> Unit,
  onDismissError: () -> Unit,
  onStartRun: () -> Unit,
  runEnabled: Boolean,
  onHeadingLayout: (TextLayoutResult) -> Unit,
  backgroundGeometry: TonalBackgroundGeometry,
) {
  val error = state.error
  when {
    state.generating ->
      GenerationProgress(
        late = state.lateGenerating,
        onCancel = onCancel,
        progress = state.generationProgress,
        elapsedSeconds = state.generationElapsedSeconds,
      )
    // One call site: switching the error banner must not recreate the animated sections.
    state.next != null ->
      NextWorkoutBody(
        next = state.next,
        dayPart = state.dayPart,
        daysSinceLast = state.daysSinceLast,
        onOpenNext = onOpenNext,
        onOpenWorkout = onOpenWorkout,
        onOpenBlock = onOpenBlock,
        onCheckin = onCheckin,
        error = error,
        onRetry = onRetry,
        onOpenSettings = onOpenSettings,
        onDismissError = onDismissError,
        onStartRun = onStartRun,
        runEnabled = runEnabled,
        onHeadingLayout = onHeadingLayout,
        backgroundGeometry = backgroundGeometry,
      )
    error != null ->
      GenerationError(
        kind = error,
        onRetry = onRetry,
        onOpenSettings = onOpenSettings,
        secondaryLabel = stringResource(R.string.today_dismiss_error),
        onSecondaryAction = onDismissError,
      )
    else ->
      NoWorkoutBody(
        state.daysSinceLast,
        onCheckin,
        onGenerateWithoutCheckin,
        onStartRun,
        state.runAvailable,
      )
  }
}

/** Material's compact height bucket ends just below 480 dp. */
private const val COMPACT_HEIGHT_DP = 480

/** The pinned actions may take at most a quarter of the space left for the workout. */
private const val PINNED_AREA_MAX_SHARE = 0.25f

/**
 * From this scale the workout text grows enough to be cut by the pinned actions. The action block
 * itself barely grows with the font, so below it the same share is kept to leave the default layout
 * unchanged.
 */
private const val LARGE_FONT_SCALE = 1.5f

internal object TodayActionTags {
  const val SCROLL = "today-scroll-content"
  const val PINNED = "today-pinned-actions"
  const val SECONDARY = "today-secondary-actions"
  const val PRIMARY = "today-primary-action"
  const val PRIMARY_ICON = "today-primary-action-icon"
  const val HERO = "today-workout-hero"
}

private enum class TodayBodySlot {
  Measure,
  Content,
}

@Composable
private fun NextWorkoutBody(
  next: NextWorkoutUi,
  dayPart: DayPart,
  daysSinceLast: Int?,
  backgroundGeometry: TonalBackgroundGeometry,
  onOpenNext: () -> Unit,
  onOpenWorkout: () -> Unit,
  onOpenBlock: (Int) -> Unit,
  onCheckin: () -> Unit,
  runEnabled: Boolean,
  error: GenerationErrorKind? = null,
  onRetry: () -> Unit = {},
  onOpenSettings: () -> Unit = {},
  onDismissError: () -> Unit = {},
  onStartRun: () -> Unit = {},
  onHeadingLayout: (TextLayoutResult) -> Unit = {},
) {
  val localDensity = LocalDensity.current
  val compactHeight =
    LocalWindowInfo.current.containerSize.height < COMPACT_HEIGHT_DP * localDensity.density
  val largeFont = localDensity.fontScale >= LARGE_FONT_SCALE
  val scrollState = rememberScrollState()
  val backgroundPainter = rememberTonalBackgroundPainter()
  var viewportOrigin by remember { mutableStateOf(Offset.Zero) }
  SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
    // Measured, never placed: the pinned height follows the real buttons rather than a guessed
    // dp value, so a taller action block on any device triggers the same layout.
    val fullActionsHeight =
      subcompose(TodayBodySlot.Measure) {
          TodayActionBlock(
            next = next,
            onOpenNext = onOpenNext,
            onCheckin = onCheckin,
            onStartRun = onStartRun,
            runEnabled = runEnabled,
            modifier = Modifier.clearAndSetSemantics {},
          )
        }
        .sumOf { it.measure(constraints.copy(minHeight = 0)).height }
    // From the large scale on, the measured share of the space left for the workout decides on the
    // real action block, so a shorter window or longer labels move the actions earlier.
    val contentHeight = (constraints.maxHeight - fullActionsHeight).coerceAtLeast(0)
    val splitActions =
      !compactHeight && largeFont && fullActionsHeight > contentHeight * PINNED_AREA_MAX_SHARE
    val body =
      subcompose(TodayBodySlot.Content) {
          Column(modifier = Modifier.fillMaxSize()) {
            Column(
              modifier =
                // The fades wrap the scroll, not its content: their bounds must be the viewport,
                // otherwise the gradients land beyond the visible edges.
                Modifier.weight(1f)
                  .fillMaxWidth()
                  .onGloballyPositioned { viewportOrigin = it.positionInWindow() }
                  .fadeOverflowToBackground(
                    scrollState.canScrollBackward,
                    backgroundPainter,
                    backgroundGeometry.size,
                    viewportOrigin - backgroundGeometry.origin,
                    fromTop = true,
                  )
                  .fadeOverflowToBackground(
                    scrollState.canScrollForward,
                    backgroundPainter,
                    backgroundGeometry.size,
                    viewportOrigin - backgroundGeometry.origin,
                  )
                  .verticalScroll(scrollState)
                  .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.xl)
                  .testTag(TodayActionTags.SCROLL),
              verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xl),
            ) {
              // Fixed indices keep the other sections from replaying when an error banner appears.
              if (error != null) {
                GenerationErrorBanner(
                  error,
                  onRetry,
                  onOpenSettings,
                  onDismissError,
                  Modifier.entrance(0),
                  retryEnabled = !next.inProgress,
                )
              }
              Greeting(dayPart, daysSinceLast, next.inProgress, compactHeight, Modifier.entrance(1))
              WorkoutHero(
                next,
                Modifier.entrance(2),
                onHeadingLayout,
                onClick = onOpenWorkout,
                onClickLabel = stringResource(R.string.today_open_workout),
              )
              Column(
                modifier = Modifier.entrance(3),
                verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
              ) {
                SectionHeader(
                  title = stringResource(R.string.today_blocks),
                  count = next.blocks.size,
                )
                val openBlockLabel = stringResource(R.string.today_open_block)
                IslandGroup(title = null) {
                  next.blocks.forEachIndexed { index, block ->
                    row(index) {
                      BlockRow(
                        block = block,
                        onClick = { onOpenBlock(index) },
                        onClickLabel = openBlockLabel,
                        actionIndex = index,
                      )
                    }
                  }
                }
              }
              // A compact window puts every action at the end of the scroll. When the pinned
              // block is too large only the secondary actions join it there.
              when {
                compactHeight ->
                  TodayActionBlock(
                    next = next,
                    onOpenNext = onOpenNext,
                    onCheckin = onCheckin,
                    onStartRun = onStartRun,
                    runEnabled = runEnabled,
                    modifier = Modifier.entrance(4),
                  )
                splitActions ->
                  TodaySecondaryActions(
                    secondaryLabel = stringResource(R.string.today_generate_new),
                    onSecondary = onCheckin,
                    blockedByWorkout = next.inProgress,
                    runLabel = stringResource(R.string.today_start_run),
                    onStartRun = onStartRun,
                    runEnabled = runEnabled,
                    modifier = Modifier.entrance(4).testTag(TodayActionTags.SECONDARY),
                  )
              }
            }
            if (!compactHeight) {
              if (splitActions) {
                TodayPinnedStart(
                  next = next,
                  onOpenNext = onOpenNext,
                  modifier = Modifier.entrance(4).testTag(TodayActionTags.PINNED),
                )
              } else {
                TodayActionBlock(
                  next = next,
                  onOpenNext = onOpenNext,
                  onCheckin = onCheckin,
                  onStartRun = onStartRun,
                  runEnabled = runEnabled,
                  modifier = Modifier.entrance(4).testTag(TodayActionTags.PINNED),
                )
              }
            }
          }
        }
        .map { it.measure(constraints) }
    val width = body.maxOfOrNull { it.width } ?: constraints.minWidth
    val height = body.maxOfOrNull { it.height } ?: constraints.minHeight
    layout(width, height) { body.forEach { it.place(0, 0) } }
  }
}

/** The action block shared by the pinned and the scrolled layouts; its parent decides placement. */
@Composable
private fun TodayActionBlock(
  next: NextWorkoutUi,
  onOpenNext: () -> Unit,
  onCheckin: () -> Unit,
  onStartRun: () -> Unit,
  runEnabled: Boolean,
  modifier: Modifier = Modifier,
) {
  TodayActions(
    primaryLabel =
      stringResource(if (next.inProgress) R.string.today_continue else R.string.today_start),
    onPrimary = onOpenNext,
    primaryIcon = Icons.Default.PlayArrow,
    secondaryLabel = stringResource(R.string.today_generate_new),
    onSecondary = onCheckin,
    blockedByWorkout = next.inProgress,
    runLabel = stringResource(R.string.today_start_run),
    onStartRun = onStartRun,
    runEnabled = runEnabled,
    modifier = modifier,
  )
}

/** Only the primary action is pinned when the full block would crowd the workout. */
@Composable
private fun TodayPinnedStart(
  next: NextWorkoutUi,
  onOpenNext: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier) {
    TodayPrimaryAction(
      label =
        stringResource(if (next.inProgress) R.string.today_continue else R.string.today_start),
      onClick = onOpenNext,
      icon = Icons.Default.PlayArrow,
    )
  }
}

/** Failure of a new request must not hide the workout the owner can still open. */
@Composable
private fun GenerationErrorBanner(
  error: GenerationErrorKind,
  onRetry: () -> Unit,
  onOpenSettings: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  /** False during a workout: a retry would generate a plan that cannot be started yet (F7). */
  retryEnabled: Boolean = true,
) {
  val colors = MaterialTheme.colorScheme
  val actionLabel =
    stringResource(if (error.needsSettings) R.string.today_settings else R.string.today_retry)
  Surface(
    modifier = modifier,
    color = colors.errorContainer,
    contentColor = colors.onErrorContainer,
    shape = MaterialTheme.shapes.large,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(AppTheme.spacing.l),
      verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        ShapedIcon(
          icon = Icons.Default.Info,
          containerColor = colors.error,
          contentColor = colors.onError,
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.today_error_title),
            style = MaterialTheme.typography.titleMedium,
          )
          Text(text = stringResource(error.bodyRes()), style = MaterialTheme.typography.bodyMedium)
        }
      }
      Text(
        text = stringResource(R.string.today_error_with_workout),
        style = MaterialTheme.typography.bodyMedium,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
        // A TextButton defaults to `primary`, which does not reach 4.5:1 on `errorContainer`.
        val actionColors = ButtonDefaults.textButtonColors(contentColor = colors.onErrorContainer)
        TextButton(
          onClick = if (error.needsSettings) onOpenSettings else onRetry,
          enabled = error.needsSettings || retryEnabled,
          colors = actionColors,
          modifier = Modifier.heightIn(min = AppTheme.sizes.touchTarget),
        ) {
          Text(text = actionLabel)
        }
        TextButton(
          onClick = onDismiss,
          colors = actionColors,
          modifier = Modifier.heightIn(min = AppTheme.sizes.touchTarget),
        ) {
          Text(text = stringResource(R.string.today_dismiss_error))
        }
      }
    }
  }
}

@Composable
private fun Greeting(
  dayPart: DayPart,
  daysSinceLast: Int?,
  inProgress: Boolean,
  compactHeight: Boolean,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
    Text(
      text =
        stringResource(
          when (dayPart) {
            DayPart.Morning -> R.string.today_greeting_morning
            DayPart.Afternoon -> R.string.today_greeting_afternoon
            DayPart.Evening -> R.string.today_greeting_evening
          },
        ),
      style = MaterialTheme.typography.displaySmall,
      modifier = Modifier.semantics { heading() },
    )
    Text(
      text =
        when {
          daysSinceLast == null && inProgress ->
            stringResource(R.string.today_first_workout_in_progress)
          daysSinceLast == null -> stringResource(R.string.today_first_workout)
          daysSinceLast == 0 -> stringResource(R.string.today_last_workout_today)
          else ->
            pluralStringResource(R.plurals.today_last_workout_days, daysSinceLast, daysSinceLast)
        },
      style = MaterialTheme.typography.bodyLarge,
      // A compact window puts this line at the centre of the tertiary tonal patch, where
      // onSurfaceVariant falls to 4.08:1 in vibrant palettes; onSurface keeps it legible.
      color =
        if (compactHeight) MaterialTheme.colorScheme.onSurface
        else MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun WorkoutHero(
  next: NextWorkoutUi,
  modifier: Modifier = Modifier,
  onHeadingLayout: (TextLayoutResult) -> Unit = {},
  onClick: () -> Unit = {},
  onClickLabel: String? = null,
) {
  val formatter = rememberAppDateFormatter()
  HeroCard(
    modifier = modifier.testTag(TodayActionTags.HERO),
    onClick = onClick,
    onClickLabel = onClickLabel,
  ) {
    // The badge shares the line, at the end edge, only while both fit: at a large font scale the
    // heading needs the whole width to keep its longest word whole, so FlowRow stacks the badge
    // below it instead.
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
      itemVerticalAlignment = Alignment.CenterVertically,
    ) {
      // The end padding keeps a gap to the badge when SpaceBetween leaves none.
      Column(modifier = Modifier.padding(end = AppTheme.spacing.s)) {
        Text(
          text =
            stringResource(
              if (next.unfinishedStart == null) R.string.today_workout_of_the_day
              else R.string.today_unfinished_workout,
            ),
          style = MaterialTheme.typography.labelLarge,
          onTextLayout = onHeadingLayout,
        )
        // The hero card provides onPrimaryContainer through LocalContentColor; a surface role
        // would be painted on its gradient background (DESIGN.md, color and contrast).
        next.unfinishedStart?.let { startDate ->
          Text(text = formatter.short(startDate), style = MaterialTheme.typography.bodyMedium)
        }
      }
      if (next.inProgress) {
        // A long label wraps inside the pill instead of clipping at a large font scale.
        StatusBadge(
          label = stringResource(R.string.today_in_progress),
          tone = BadgeTone.Neutral,
          wrapLabel = true,
        )
      }
    }
    Text(
      text = workoutTitle(next.title, next.isRunSession).breakableAfterHyphens(),
      style = MaterialTheme.typography.headlineSmallEmphasized,
      modifier = Modifier.sharedTitle(workoutTitleKey(next.id)),
    )
    StatTileRow(
      parts =
        workoutStatParts(
          minutes = next.estimatedMinutes,
          blocks = next.blocks.size,
          exercises = next.blocks.sumOf { it.itemCount },
        ),
      containerColor = MaterialTheme.colorScheme.surfaceBright,
      contentColor = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.padding(top = AppTheme.spacing.s),
    )
  }
}

private enum class BlockRowSlot {
  Probe,
  Row,
}

internal object BlockRowTags {
  const val ROOT = "block-row"
  const val ICON = "block-row-icon"

  /** The clickable row of one block; the root above also holds the unplaced measuring copy. */
  fun action(index: Int) = "block-row-action-$index"
}

/**
 * The block row of `main` with the dose chip trailing, unless the widest word of the block name
 * does not fit beside the chip: then the chip moves under the format line, at the text column's
 * start. The decision measures the headline width the trailing row really offers, so it follows the
 * screen width and font size without a fontScale threshold. A trailing chip that wraps stays
 * vertically centered; one that would take more than two lines moves under the format line too
 * (#440). The measured line counts of the name and the format decide whether the leading icon is
 * centered or top-aligned.
 */
@Composable
internal fun BlockRow(
  block: BlockLine,
  onClick: (() -> Unit)? = null,
  onClickLabel: String? = null,
  actionIndex: Int? = null,
) {
  val name = stringResource(block.kind.labelRes())
  val nameStyle = MaterialTheme.typography.titleMedium
  val measurer = rememberTextMeasurer()
  val widestWord =
    remember(name, nameStyle, measurer) {
      name
        .split(' ')
        .filter { it.isNotEmpty() }
        .maxOfOrNull {
          measurer.measure(it, nameStyle).size.width
        } ?: 0
    }
  val chipTextStyle = MaterialTheme.typography.labelLarge
  val chipPadding = AppTheme.spacing.xs
  val nameLayouts = remember { mutableListOf<TextLayoutResult>() }
  val formatLayouts = remember { mutableListOf<TextLayoutResult>() }
  SubcomposeLayout(Modifier.fillMaxWidth().testTag(BlockRowTags.ROOT)) { constraints ->
    nameLayouts.clear()
    formatLayouts.clear()
    var headlineWidth = Constraints.Infinity
    var chipHeight = 0
    // Measured only, never placed: it reports the headline width beside the chip and the real line
    // counts of the texts that share the content column.
    subcompose(BlockRowSlot.Probe) {
        BlockIslandRow(
          block = block,
          inline = true,
          modifier = Modifier.clearAndSetSemantics {},
          headlineModifier =
            Modifier.layout { measurable, headline ->
              headlineWidth = headline.maxWidth
              val placeable = measurable.measure(headline)
              layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            },
          onNameLayout = { nameLayouts.add(it) },
          onFormatLayout = { formatLayouts.add(it) },
          chipModifier =
            Modifier.layout { measurable, chip ->
              val placeable = measurable.measure(chip)
              chipHeight = placeable.height
              layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            },
        )
      }
      .forEach { it.measure(constraints) }
    val threeLineChipHeight =
      measurer.measure(THREE_LINES, chipTextStyle, density = this).size.height +
        2 * chipPadding.roundToPx()
    val inline = trailingChipFits(widestWord, headlineWidth, chipHeight, threeLineChipHeight)
    // The dose chip is a single line; it joins the content column only when it stops trailing.
    val topAlign =
      shouldTopAlignLeadingIcon(
        kindLines = nameLayouts.lastOrNull()?.lineCount ?: 1,
        formatLines = formatLayouts.lastOrNull()?.lineCount ?: 1,
        extraLines = if (inline) 0 else 1,
      )
    val row =
      subcompose(BlockRowSlot.Row) {
          BlockIslandRow(
            block = block,
            inline = inline,
            topAlign = topAlign,
            onClick = onClick,
            onClickLabel = onClickLabel,
            // The exercises of the block are not listed here, so the row must open them (#608).
            modifier =
              Modifier.semantics { this[BlockSummary] = true }
                .then(actionIndex?.let { Modifier.testTag(BlockRowTags.action(it)) } ?: Modifier),
          )
        }
        .map { it.measure(constraints) }
    val width = row.maxOfOrNull { it.width } ?: constraints.minWidth
    val height = row.maxOfOrNull { it.height } ?: constraints.minHeight
    layout(width, height) { row.forEach { it.place(0, 0) } }
  }
}

/**
 * The transparent `ListItem` of the block row (touch-target minimum) with the chip either trailing
 * or under the format line. [topAlign] comes from the measured line count of every content text: a
 * two-line row keeps its content centered and the trailing chip centered with it, while three or
 * more lines align the leading icon with the top of the first text line, as Material 3 does for
 * three-line list items.
 */
@Composable
private fun BlockIslandRow(
  block: BlockLine,
  inline: Boolean,
  modifier: Modifier = Modifier,
  headlineModifier: Modifier = Modifier,
  chipModifier: Modifier = Modifier,
  topAlign: Boolean = !inline,
  onNameLayout: (TextLayoutResult) -> Unit = {},
  onFormatLayout: (TextLayoutResult) -> Unit = {},
  onClick: (() -> Unit)? = null,
  onClickLabel: String? = null,
) {
  ListItem(
    leadingContent = { BlockKindIcon(block.kind, modifier = Modifier.testTag(BlockRowTags.ICON)) },
    trailingContent = if (inline) ({ BlockDoseChip(block, chipModifier) }) else null,
    supportingContent = {
      Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
        Text(
          text = stringResource(block.format.labelRes()),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          onTextLayout = onFormatLayout,
        )
        if (!inline) BlockDoseChip(block)
      }
    },
    verticalAlignment = if (topAlign) Alignment.Top else Alignment.CenterVertically,
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    modifier =
      modifier
        .heightIn(min = AppTheme.sizes.touchTarget)
        .then(
          onClick?.let { action ->
            Modifier.clickable(role = Role.Button, onClickLabel = onClickLabel) { action() }
          } ?: Modifier,
        ),
  ) {
    Text(
      text = stringResource(block.kind.labelRes()),
      style = MaterialTheme.typography.titleMedium,
      modifier = headlineModifier,
      onTextLayout = onNameLayout,
    )
  }
}

@Composable
private fun BlockDoseChip(block: BlockLine, modifier: Modifier = Modifier) {
  DoseChip(
    DosePart(
      value = block.itemCount.toString(),
      unit = pluralStringResource(CoreR.plurals.stat_unit_exercises, block.itemCount),
    ),
    modifier = modifier,
  )
}

/**
 * The dose chip trails the block name while the widest word of the name fits beside it and the
 * chip, wrapped or not, takes at most two lines: it is lower than [threeLineChipHeight], the height
 * of a three-line chip. Otherwise the chip moves under the format line.
 */
internal fun trailingChipFits(
  widestWord: Int,
  headlineWidth: Int,
  chipHeight: Int,
  threeLineChipHeight: Int,
): Boolean = widestWord <= headlineWidth && chipHeight < threeLineChipHeight

/** Three lines of chip text, measured for the height of a three-line chip. */
private const val THREE_LINES = "0\n0\n0"

@Composable
private fun NoWorkoutBody(
  daysSinceLast: Int?,
  onCheckin: () -> Unit,
  onGenerateWithoutCheckin: () -> Unit,
  onStartRun: () -> Unit,
  runEnabled: Boolean,
) {
  Column(modifier = Modifier.fillMaxSize()) {
    EmptyState(
      title = stringResource(R.string.today_no_workout_title),
      body =
        when {
          daysSinceLast == null -> stringResource(R.string.today_no_workouts)
          daysSinceLast == 0 -> stringResource(R.string.today_last_workout_today)
          else ->
            pluralStringResource(
              R.plurals.today_last_workout_days,
              daysSinceLast,
              daysSinceLast,
            )
        },
      modifier = Modifier.weight(1f),
      icon = AppIcons.Dumbbell,
      titleStyle = MaterialTheme.typography.displaySmall,
    )
    TodayActions(
      primaryLabel = stringResource(R.string.today_checkin_generate),
      onPrimary = onCheckin,
      primaryIcon = Icons.Default.PlayArrow,
      secondaryLabel = stringResource(R.string.today_generate_without_checkin),
      onSecondary = onGenerateWithoutCheckin,
      runLabel = stringResource(R.string.today_start_run),
      onStartRun = onStartRun,
      runEnabled = runEnabled,
    )
  }
}

/** One horizontal inset for every action: the parent supplies no extra padding. */
@Composable
private fun TodayActions(
  primaryLabel: String,
  onPrimary: () -> Unit,
  modifier: Modifier = Modifier,
  primaryIcon: ImageVector? = null,
  secondaryLabel: String? = null,
  onSecondary: () -> Unit = {},
  runLabel: String? = null,
  onStartRun: () -> Unit = {},
  runEnabled: Boolean = true,
  blockedByWorkout: Boolean = false,
) {
  Column(modifier) {
    TodayPrimaryAction(primaryLabel, onPrimary, icon = primaryIcon)
    TodaySecondaryActions(
      secondaryLabel = secondaryLabel,
      onSecondary = onSecondary,
      runLabel = runLabel,
      onStartRun = onStartRun,
      runEnabled = runEnabled,
      blockedByWorkout = blockedByWorkout,
    )
  }
}

@Composable
private fun TodayPrimaryAction(
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  icon: ImageVector? = null,
) {
  Button(
    onClick = onClick,
    modifier =
      modifier
        .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.m)
        .fillMaxWidth()
        .heightIn(min = AppTheme.sizes.primaryAction)
        .testTag(TodayActionTags.PRIMARY),
  ) {
    if (icon != null) {
      Icon(
        icon,
        contentDescription = null,
        modifier = Modifier.testTag(TodayActionTags.PRIMARY_ICON),
      )
      Spacer(Modifier.width(AppTheme.spacing.s))
    }
    // A wrapped label centers its lines; the default start alignment puts the second line under
    // the first word instead of under the middle of the button.
    Text(
      text = label,
      style = MaterialTheme.typography.titleMedium,
      textAlign = TextAlign.Center,
    )
  }
}

/**
 * The two secondary buttons are grouped so they can move together to the end of the scroll. With
 * [blockedByWorkout] no other workout can be prepared or started, and one line above says why (F7).
 */
@Composable
private fun TodaySecondaryActions(
  secondaryLabel: String?,
  onSecondary: () -> Unit,
  runLabel: String?,
  onStartRun: () -> Unit,
  runEnabled: Boolean,
  blockedByWorkout: Boolean,
  modifier: Modifier = Modifier,
) {
  Column(modifier) {
    if (blockedByWorkout) {
      Text(
        text = stringResource(CoreR.string.workout_in_progress_first),
        style = MaterialTheme.typography.bodyMedium,
        textAlign = TextAlign.Center,
        modifier =
          Modifier.fillMaxWidth()
            .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.xs),
      )
    }
    if (secondaryLabel != null) {
      TextButton(
        onClick = onSecondary,
        enabled = !blockedByWorkout,
        modifier =
          Modifier.fillMaxWidth()
            .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.xs)
            .heightIn(min = AppTheme.sizes.touchTarget),
      ) {
        Text(text = secondaryLabel)
      }
    }
    if (runLabel != null) {
      TextButton(
        onClick = onStartRun,
        enabled = runEnabled,
        modifier =
          Modifier.fillMaxWidth()
            .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.xs)
            .heightIn(min = AppTheme.sizes.touchTarget),
      ) {
        Text(text = runLabel)
      }
    }
  }
}

/** Test hook for the sheet's confirm button, separate from Today's own run action. */
const val RUN_PLACE_CONFIRM_TAG = "run_place_confirm"

/** Test hook for the play icon of the confirm button. */
internal const val RUN_PLACE_CONFIRM_ICON_TAG = "run_place_confirm_icon"

/** Test hook for the row that replaces the choice when only one place is suitable. */
internal const val RUN_PLACE_ROW_TAG = "run_place_row"

/** Place choice of a run session: a fully expanded sheet keeps the confirm button above the IME. */
@Composable
internal fun RunPlaceSheet(
  state: RunPlacesUi,
  onSelect: (String) -> Unit,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
  onRetry: () -> Unit,
  onOpenSettings: () -> Unit,
  sheetState: SheetState = rememberRunPlaceSheetState(),
) {
  AppModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    RunPlaceSheetContent(state, onSelect, onConfirm, onDismiss, onRetry, onOpenSettings)
  }
}

@Composable
internal fun rememberRunPlaceSheetState(): SheetState =
  rememberBottomSheetState(
    initialValue = SheetValue.Hidden,
    enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
  )

/** Sheet body without the modal window, so it can be previewed and captured in screenshots. */
@Composable
internal fun RunPlaceSheetContent(
  state: RunPlacesUi,
  onSelect: (String) -> Unit,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
  onRetry: () -> Unit = {},
  onOpenSettings: () -> Unit = {},
) {
  Column(
    modifier =
      Modifier.fillMaxWidth()
        .imePadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.m)
        .sheetBottomInset(),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
  ) {
    Text(
      text = stringResource(R.string.today_start_run),
      style = MaterialTheme.typography.titleLarge,
    )
    if (state.failed) {
      Text(
        text = stringResource(R.string.today_run_read_error),
        style = MaterialTheme.typography.bodyLarge,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
        TextButton(
          onClick = onRetry,
          modifier = Modifier.heightIn(min = AppTheme.sizes.touchTarget),
        ) {
          Text(text = stringResource(R.string.today_retry))
        }
        TextButton(
          onClick = onOpenSettings,
          modifier = Modifier.heightIn(min = AppTheme.sizes.touchTarget),
        ) {
          Text(text = stringResource(R.string.today_settings))
        }
      }
    } else if (state.noPlace) {
      Text(
        text = stringResource(R.string.today_run_no_place),
        style = MaterialTheme.typography.bodyLarge,
      )
      TextButton(
        onClick = onOpenSettings,
        modifier = Modifier.fillMaxWidth().heightIn(min = AppTheme.sizes.touchTarget),
      ) {
        Text(text = stringResource(R.string.today_open_settings))
      }
    } else {
      Text(
        text = stringResource(R.string.today_run_place),
        style = MaterialTheme.typography.labelLarge,
      )
      val onlyPlace = state.places.singleOrNull()
      if (onlyPlace != null) {
        RunPlaceRow(onlyPlace)
      } else {
        ChoiceButtonGroup(
          options = state.places.map(Place::id),
          selected = state.selectedId,
          optionLabel = { id ->
            val place = state.places.first { it.id == id }
            placeDisplayName(place.name, place.type).breakableAfterHyphens()
          },
          onSelect = onSelect,
          allowOverflow = false,
          stackWhenCrowded = true,
        )
      }
    }
    if (state.saveFailed) {
      Text(
        text = stringResource(R.string.today_run_save_error),
        style = MaterialTheme.typography.bodyMedium,
      )
    }
    Button(
      onClick = onConfirm,
      enabled = !state.noPlace && !state.failed && !state.starting && state.selectedId != null,
      modifier =
        Modifier.fillMaxWidth()
          .heightIn(min = AppTheme.sizes.primaryAction)
          .testTag(RUN_PLACE_CONFIRM_TAG),
    ) {
      Icon(
        Icons.Default.PlayArrow,
        contentDescription = null,
        modifier = Modifier.testTag(RUN_PLACE_CONFIRM_ICON_TAG),
      )
      Spacer(Modifier.width(AppTheme.spacing.s))
      Text(text = stringResource(R.string.today_start_run), textAlign = TextAlign.Center)
    }
    TextButton(
      onClick = onDismiss,
      modifier = Modifier.fillMaxWidth().heightIn(min = AppTheme.sizes.touchTarget),
    ) {
      Text(text = stringResource(R.string.today_cancel))
    }
  }
}

/**
 * The only suitable place is a fact, not a choice: a filled option would read as a second Start.
 */
@Composable
private fun RunPlaceRow(place: Place) {
  IslandGroup(title = null, modifier = Modifier.testTag(RUN_PLACE_ROW_TAG)) {
    row(place.id) {
      IslandRow(
        headline = placeDisplayName(place.name, place.type).breakableAfterHyphens(),
        leadingContent = {
          ShapedIcon(Icons.Default.LocationOn, modifier = Modifier.islandRowAnchor())
        },
        avoidCrowdedTrailing = true,
      )
    }
  }
}

@Preview
@Composable
private fun RunPlaceSheetPreview() {
  AppTheme {
    Surface {
      RunPlaceSheetContent(
        RunPlacesUi(
          places =
            listOf(
              Place("park", "Park", PlaceType.Outdoors),
              Place("home", "Home", PlaceType.Home),
            ),
          selectedId = "park",
        ),
        {},
        {},
        {},
      )
    }
  }
}

private val previewBlocks =
  listOf(
    BlockLine(BlockKind.Warmup, BlockFormat.Flow, 3),
    BlockLine(BlockKind.Strength, BlockFormat.Sets, 2),
    BlockLine(BlockKind.Metcon, BlockFormat.Intervals, 4),
  )

@Composable
private fun StatePreview(state: TodayUiState) {
  AppTheme { Surface { TodayScreen(state, {}, {}, {}, {}, {}) } }
}

@Preview
@Composable
private fun LoadingTodayPreview() {
  AppTheme { Surface { TodayScreen(TodayUiState.Loading, {}, {}, {}, {}, {}) } }
}

@Preview
@Composable
private fun ReadErrorTodayPreview() {
  StatePreview(TodayUiState.Error)
}

@Preview
@Composable
private fun NeedsSetupTodayPreview() {
  StatePreview(TodayUiState.NeedsSetup)
}

@Preview
@Composable
private fun ReadyTodayPreview() {
  StatePreview(
    TodayUiState.Ready(
      NextWorkoutUi("synthetic-workout", "Air Runner Intervals", 45, previewBlocks, false),
      3,
      false,
      null,
      DayPart.Evening,
    ),
  )
}

@Preview
@Composable
private fun UnfinishedWorkoutTodayPreview() {
  StatePreview(
    TodayUiState.Ready(
      NextWorkoutUi(
        "synthetic-workout",
        "Air Runner Intervals",
        45,
        previewBlocks,
        true,
        unfinishedStart = LocalDate.of(2026, 12, 9),
      ),
      5,
      false,
      null,
      DayPart.Evening,
    ),
  )
}

@Preview
@Composable
private fun NoWorkoutTodayPreview() {
  StatePreview(TodayUiState.Ready(null, 5, false, null))
}

@Preview
@Composable
private fun GeneratingTodayPreview() {
  StatePreview(TodayUiState.Ready(null, 5, true, null))
}

@Preview
@Composable
private fun LateGeneratingTodayPreview() {
  StatePreview(TodayUiState.Ready(null, 5, true, null, lateGenerating = true))
}

@Preview
@Composable
private fun ErrorTodayPreview() {
  StatePreview(TodayUiState.Ready(null, 5, false, GenerationErrorKind.Offline))
}

@Preview
@Composable
private fun ErrorWithWorkoutTodayPreview() {
  StatePreview(
    TodayUiState.Ready(
      NextWorkoutUi("synthetic-workout", "Air Runner Intervals", 45, previewBlocks, false),
      3,
      false,
      GenerationErrorKind.Offline,
      DayPart.Evening,
    ),
  )
}
