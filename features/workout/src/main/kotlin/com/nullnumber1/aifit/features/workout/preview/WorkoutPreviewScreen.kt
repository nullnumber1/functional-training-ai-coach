package com.nullnumber1.aifit.features.workout.preview

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.TwoRowsTopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.ui.R as CoreUiR
import com.nullnumber1.aifit.core.ui.component.AppIcons
import com.nullnumber1.aifit.core.ui.component.BlockHeader
import com.nullnumber1.aifit.core.ui.component.BlockHeaderState
import com.nullnumber1.aifit.core.ui.component.ButtonIconLabel
import com.nullnumber1.aifit.core.ui.component.DoseChipRow
import com.nullnumber1.aifit.core.ui.component.EmptyState
import com.nullnumber1.aifit.core.ui.component.FormColumn
import com.nullnumber1.aifit.core.ui.component.ShapedIcon
import com.nullnumber1.aifit.core.ui.component.StatTileRow
import com.nullnumber1.aifit.core.ui.component.TonalBackground
import com.nullnumber1.aifit.core.ui.component.TonalBackgroundGeometry
import com.nullnumber1.aifit.core.ui.component.breakableAfterHyphens
import com.nullnumber1.aifit.core.ui.component.entrance
import com.nullnumber1.aifit.core.ui.component.fadeOverflowToBackground
import com.nullnumber1.aifit.core.ui.component.isLowWindow
import com.nullnumber1.aifit.core.ui.component.island.IslandGroup
import com.nullnumber1.aifit.core.ui.component.island.IslandRow
import com.nullnumber1.aifit.core.ui.component.island.islandRowAnchor
import com.nullnumber1.aifit.core.ui.component.keepCursorClearOfFades
import com.nullnumber1.aifit.core.ui.component.rememberTonalBackgroundPainter
import com.nullnumber1.aifit.core.ui.component.workoutStatParts
import com.nullnumber1.aifit.core.ui.label.doseParts
import com.nullnumber1.aifit.core.ui.label.timerParts
import com.nullnumber1.aifit.core.ui.label.workoutTitle
import com.nullnumber1.aifit.core.ui.motion.TwoRowsTopBarSettle
import com.nullnumber1.aifit.core.ui.motion.flexibleTitlePlacement
import com.nullnumber1.aifit.core.ui.motion.rememberTwoRowsTopBar
import com.nullnumber1.aifit.core.ui.motion.sharedTitle
import com.nullnumber1.aifit.core.ui.motion.twoRowsTitleEndInset
import com.nullnumber1.aifit.core.ui.motion.workoutTitleKey
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.model.BlockUi
import com.nullnumber1.aifit.features.workout.model.ItemUi
import com.nullnumber1.aifit.features.workout.model.PlanUiMapper
import kotlin.time.TimeSource

/** Test hooks for the two title rows of the collapsing header. */
internal const val PREVIEW_TITLE_EXPANDED = "preview_title_expanded"
internal const val PREVIEW_TITLE_COLLAPSED = "preview_title_collapsed"
internal const val PREVIEW_CONTENT_COLUMN_TAG = "preview_content_column"

/** Test hooks for the split action layout at large font scales. */
internal object PreviewActionTags {
  const val SCROLL = "preview-scroll-content"
  const val PINNED = "preview-pinned-actions"
  const val REWORK = "preview-rework-actions"
  const val APP_BAR = "preview-app-bar"

  /** One block of the plan, from its header to its last row. */
  fun block(index: Int) = "preview-block-$index"
}

private const val PREVIEW_PLAN_TITLE = "Full body strength"

/** The pinned action may take at most a quarter of the space left for the plan. */
private const val PINNED_AREA_MAX_SHARE = 0.25f

/**
 * From this scale the plan grows while the fixed-height actions keep their room. Below it the
 * preview keeps its original layout: the rework field stays pinned.
 */
private const val LARGE_FONT_SCALE = 1.5f

private enum class PreviewBodySlot {
  Measure,
  Content,
}

/**
 * Stateless F4/F6 preview: rationale, blocks and the rework field. The host owns the state and
 * turns every callback into an event. The field edits [feedbackField] itself and does not show
 * [PreviewUiState.Content.feedback], which follows it (#688).
 */
@Composable
fun WorkoutPreviewScreen(
  state: PreviewUiState,
  onBack: () -> Unit,
  onStart: () -> Unit,
  onItemClick: (block: Int, item: Int) -> Unit,
  onTimerClick: (block: Int) -> Unit,
  onAddItem: (block: Int) -> Unit,
  onConfirmSuggestion: (block: Int, item: Int) -> Unit,
  feedbackField: TextFieldState,
  onRework: () -> Unit,
  onDismissConfirmError: () -> Unit,
  modifier: Modifier = Modifier,
  onDictate: () -> Unit = {},
  workoutId: String = "",
  timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic,
  onCancelRework: (() -> Unit)? = null,
  blockIndex: Int? = null,
) {
  var backgroundGeometry by remember {
    mutableStateOf(TonalBackgroundGeometry(Size.Zero, Offset.Zero))
  }
  val scrollState = rememberScrollState()
  val (scrollBehavior, topBarSettle) =
    rememberTwoRowsTopBar(
      showsContent = state is PreviewUiState.Content,
      scrollState,
      lowWindow = isLowWindow(),
    )
  TonalBackground(modifier = modifier.fillMaxSize(), onGeometry = { backgroundGeometry = it }) {
    when (state) {
      PreviewUiState.Loading -> LoadingBody()
      PreviewUiState.NotFound -> NotFoundBody()
      is PreviewUiState.Content ->
        ContentBody(
          state,
          backgroundGeometry,
          scrollState,
          scrollBehavior,
          topBarSettle,
          onBack,
          onStart,
          onItemClick,
          onTimerClick,
          onAddItem,
          onConfirmSuggestion,
          feedbackField,
          onRework,
          onDismissConfirmError,
          onDictate,
          workoutId,
          timeSource,
          onCancelRework,
          blockIndex,
        )
    }
  }
}

@Composable
private fun LoadingBody() {
  Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
}

@Composable
private fun NotFoundBody() {
  EmptyState(
    title = stringResource(R.string.preview_not_found_title),
    body = stringResource(R.string.preview_not_found_body),
    icon = Icons.Default.Search,
    modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing),
  )
}

@Composable
private fun ContentBody(
  state: PreviewUiState.Content,
  backgroundGeometry: TonalBackgroundGeometry,
  scrollState: ScrollState,
  scrollBehavior: TopAppBarScrollBehavior,
  topBarSettle: TwoRowsTopBarSettle,
  onBack: () -> Unit,
  onStart: () -> Unit,
  onItemClick: (block: Int, item: Int) -> Unit,
  onTimerClick: (block: Int) -> Unit,
  onAddItem: (block: Int) -> Unit,
  onConfirmSuggestion: (block: Int, item: Int) -> Unit,
  feedbackField: TextFieldState,
  onRework: () -> Unit,
  onDismissConfirmError: () -> Unit,
  onDictate: () -> Unit,
  workoutId: String,
  timeSource: TimeSource.WithComparableMarks,
  onCancelRework: (() -> Unit)?,
  blockIndex: Int?,
) {
  // In a low window nothing is pinned: the actions alone would cover the first block.
  val lowWindow = isLowWindow()
  val largeFont = LocalDensity.current.fontScale >= LARGE_FONT_SCALE
  val backgroundPainter = rememberTonalBackgroundPainter()
  var viewportOrigin by remember { mutableStateOf(Offset.Zero) }
  // Tops of the blocks inside the plan. They depend neither on the scroll position nor on the place
  // of the plan in the window, which is not known yet when the first block is placed.
  val blockTops = remember { mutableStateMapOf<Int, Float>() }
  val planEditable = !state.inProgress
  ScrollToBlockOnce(blockIndex, blockTops, scrollState, topBarSettle)
  val (titleBottomPadding, titleRowHeight) =
    with(LocalDensity.current) {
      (AppTheme.spacing.l + AppTheme.spacing.m).roundToPx() to
        (TopAppBarDefaults.LargeFlexibleAppBarWithoutSubtitleExpandedHeight -
            TopAppBarDefaults.LargeAppBarCollapsedHeight)
          .roundToPx()
    }
  val titleEndInset =
    with(LocalDensity.current) { (AppTheme.spacing.l - AppTheme.spacing.s).roundToPx() }
  Column(Modifier.fillMaxSize().unpinnedInsets(lowWindow)) {
    val title = workoutTitle(state.title, state.isRunSession).breakableAfterHyphens()
    // LargeFlexibleTopAppBar composes its title slot twice (expanded and collapsed rows), so a
    // shared key on both would never let the nav settle. Keep it on the expanded row only.
    TwoRowsTopAppBar(
      modifier = Modifier.testTag(PreviewActionTags.APP_BAR),
      title = { expanded ->
        if (expanded) {
          Text(
            text = title,
            style = MaterialTheme.typography.displaySmall,
            modifier =
              // The expanded row is as tall as its title, never lower than its own height.
              Modifier.onSizeChanged {
                  topBarSettle.expandedRowHeight = maxOf(titleRowHeight, it.height)
                }
                .twoRowsTitleEndInset(titleEndInset)
                .flexibleTitlePlacement(titleBottomPadding, titleRowHeight)
                .testTag(PREVIEW_TITLE_EXPANDED)
                .then(
                  Modifier.sharedTitle(workoutTitleKey(workoutId)),
                ),
          )
        } else {
          Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            // The collapsed title wraps between words and keeps every word; the fade below the
            // bar softens the cut instead of clipping the text.
            modifier = Modifier.testTag(PREVIEW_TITLE_COLLAPSED),
          )
        }
      },
      navigationIcon = {
        IconButton(onClick = onBack) {
          Icon(
            Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.preview_back),
          )
        }
      },
      collapsedHeight = TopAppBarDefaults.LargeAppBarCollapsedHeight,
      expandedHeight = TopAppBarDefaults.LargeFlexibleAppBarWithoutSubtitleExpandedHeight,
      colors =
        TopAppBarDefaults.topAppBarColors(
          containerColor = Color.Transparent,
          // The scrolled bar stays on the TonalBackground like the pinned area below the
          // viewport: the content fade must end in the pixels behind both (#396, #523).
          scrolledContainerColor = Color.Transparent,
        ),
      scrollBehavior = scrollBehavior,
    )
    SubcomposeLayout(Modifier.weight(1f).fillMaxWidth()) { constraints ->
      // Measured, never placed: the pinned height follows the real actions rather than a guessed
      // dp value, so a taller action block on any device triggers the same split.
      val fullActionsHeight =
        subcompose(PreviewBodySlot.Measure) {
            // The copy shows the same text in a field of its own and takes no focus, so it can
            // never edit what the owner types (#688).
            val shownText = feedbackField.text.toString()
            val measuredField = remember(shownText) { TextFieldState(shownText) }
            PreviewBottomArea(
              // A failed confirmation must not move the feedback field into the plan.
              state = state.copy(confirmError = false),
              onStart = onStart,
              feedbackField = measuredField,
              onRework = onRework,
              onDismissConfirmError = onDismissConfirmError,
              onDictate = onDictate,
              onCancelRework = onCancelRework,
              timeSource = timeSource,
              includeRework = !state.inProgress,
              modifier = Modifier.focusProperties { canFocus = false }.clearAndSetSemantics {},
            )
          }
          .sumOf { it.measure(constraints.copy(minHeight = 0)).height }
      val contentHeight = (constraints.maxHeight - fullActionsHeight).coerceAtLeast(0)
      val splitActions = largeFont && fullActionsHeight > contentHeight * PINNED_AREA_MAX_SHARE
      val body =
        subcompose(PreviewBodySlot.Content) {
            Column(Modifier.fillMaxSize()) {
              FormColumn(
                modifier =
                  // The fades wrap the viewport, not its content: their bounds must be the
                  // visible edges, otherwise the gradient lands beyond the clipped content.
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
                    .nestedScroll(scrollBehavior.nestedScrollConnection)
                    .verticalScroll(scrollState)
                    .keepCursorClearOfFades(scrollState)
                    .padding(AppTheme.spacing.l)
                    .testTag(PreviewActionTags.SCROLL),
                verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xl),
              ) {
                PreviewPlan(
                  state = state,
                  lowWindow = lowWindow,
                  scrollFeedback = lowWindow || splitActions,
                  onBlockTop = { index, top -> blockTops[index] = top },
                  onStart = onStart,
                  feedbackField = feedbackField,
                  onRework = onRework,
                  onDismissConfirmError = onDismissConfirmError,
                  onDictate = onDictate,
                  onCancelRework = onCancelRework,
                  timeSource = timeSource,
                  onItemClick = onItemClick,
                  onTimerClick = onTimerClick,
                  onAddItem = onAddItem,
                  onConfirmSuggestion = onConfirmSuggestion,
                )
              }
              if (!lowWindow) {
                PreviewBottomArea(
                  state = state,
                  onStart = onStart,
                  feedbackField = feedbackField,
                  onRework = onRework,
                  onDismissConfirmError = onDismissConfirmError,
                  onDictate = onDictate,
                  onCancelRework = onCancelRework,
                  timeSource = timeSource,
                  includeRework = !splitActions && planEditable,
                  includeConfirmError = splitActions,
                  modifier = Modifier.testTag(PreviewActionTags.PINNED),
                )
              } else {
                PinnedConfirmError(state, onDismissConfirmError)
              }
            }
          }
          .map { it.measure(constraints) }
      val width = body.maxOfOrNull { it.width } ?: constraints.minWidth
      val height = body.maxOfOrNull { it.height } ?: constraints.minHeight
      layout(width, height) { body.forEach { it.place(0, 0) } }
    }
  }
}

/**
 * Scrolls the requested block to the top of the viewport once, right below the fade that dims
 * whatever scrolls under the top edge. The target waits for the block position, and the flag keeps
 * a later layout pass or the owner's own scrolling from moving the plan again. It is saved with the
 * scroll position: rotation, process death or coming back from the run must not jump to the block a
 * second time.
 *
 * A programmatic scroll does not pass through the header, so the header is collapsed here, as it is
 * after a drag to the same place. Otherwise it would stay expanded over scrolled content and jump
 * to its collapsed height on the next restore.
 */
@Composable
private fun ScrollToBlockOnce(
  blockIndex: Int?,
  blockTops: Map<Int, Float>,
  scrollState: ScrollState,
  topBarSettle: TwoRowsTopBarSettle,
) {
  // The height of the fade that fadeOverflowToBackground draws at the top edge.
  val topFade = with(LocalDensity.current) { AppTheme.spacing.xl.toPx() }
  // The padding of the plan inside the scroll; the tops of the blocks start below it.
  val planPadding = with(LocalDensity.current) { AppTheme.spacing.l.toPx() }
  var scrolled by rememberSaveable(blockIndex) { mutableStateOf(false) }
  LaunchedEffect(blockIndex, blockIndex?.let(blockTops::get), scrolled) {
    if (scrolled) return@LaunchedEffect
    val index = blockIndex ?: return@LaunchedEffect
    val top = blockTops[index] ?: return@LaunchedEffect
    val target = (planPadding + top - topFade).toInt()
    scrollState.scrollTo(target.coerceAtLeast(0))
    // A title that is not measured yet settles against the new scroll position by itself.
    val titleHeight = topBarSettle.expandedRowHeight
    if (scrollState.value > 0 && titleHeight > 0) {
      topBarSettle.settle(titleHeight, contentScrolled = true)
    }
    scrolled = true
  }
}

/** Everything that scrolls: the plan and the actions that are not pinned in this window. */
@Composable
private fun ColumnScope.PreviewPlan(
  state: PreviewUiState.Content,
  lowWindow: Boolean,
  scrollFeedback: Boolean,
  onBlockTop: (block: Int, top: Float) -> Unit,
  onStart: () -> Unit,
  feedbackField: TextFieldState,
  onRework: () -> Unit,
  onDismissConfirmError: () -> Unit,
  onDictate: () -> Unit,
  onCancelRework: (() -> Unit)?,
  timeSource: TimeSource.WithComparableMarks,
  onItemClick: (block: Int, item: Int) -> Unit,
  onTimerClick: (block: Int) -> Unit,
  onAddItem: (block: Int) -> Unit,
  onConfirmSuggestion: (block: Int, item: Int) -> Unit,
) {
  val planEditable = !state.inProgress
  val feedbackInView = rememberReworkErrorInView(state.reworkError, lowWindow)
  PreviewSummary(state)
  // Presentation-only highlight of the next editable block: a locked block has
  // recorded facts (F6, D19) and is frozen, so it is never the one offered for
  // editing here. The run has not started, so this block is "up next", not the
  // current block of a live workout.
  val currentIndex = state.blocks.indexOfFirst { !it.completed && !it.locked }
  state.blocks.forEachIndexed { index, block ->
    BlockIsland(
      block,
      currentIndex,
      onItemClick,
      onTimerClick,
      onAddItem,
      onConfirmSuggestion,
      editable = planEditable,
      modifier =
        Modifier.onGloballyPositioned { coordinates ->
            onBlockTop(index, coordinates.positionInParent().y)
          }
          .testTag(PreviewActionTags.block(index))
          .entrance(index + 2),
    )
  }
  // At large font only the start action is pinned; the rework field keeps its
  // order and style at the end of the plan. A started workout keeps its plan: the
  // rework action is not offered here.
  if (scrollFeedback && planEditable) {
    PreviewFeedback(
      // The error stays outside the scrolled plan, where the tapped exercise is visible.
      state = state.copy(confirmError = false),
      feedbackField = feedbackField,
      onRework = onRework,
      onDismissConfirmError = onDismissConfirmError,
      onDictate = onDictate,
      onCancelRework = onCancelRework,
      timeSource = timeSource,
      modifier = Modifier.entrance(state.blocks.size + 2).bringIntoViewRequester(feedbackInView),
    )
  }
  if (lowWindow) PreviewStart(state, onStart)
}

/** In a low window nothing is pinned, so the scroll itself keeps clear of the system bars. */
@Composable
private fun Modifier.unpinnedInsets(lowWindow: Boolean): Modifier =
  if (lowWindow) {
    windowInsetsPadding(
      WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
    )
  } else {
    this
  }

/** The size of the plan and the reason for it; a free run has no reason to show (#715). */
@Composable
private fun ColumnScope.PreviewSummary(state: PreviewUiState.Content) {
  StatTileRow(
    workoutStatParts(
      minutes = state.estimatedMinutes,
      blocks = state.blocks.size,
      exercises = state.blocks.sumOf { it.items.size },
    ),
    modifier = Modifier.fillMaxWidth().entrance(0).testTag(PREVIEW_CONTENT_COLUMN_TAG),
  )
  if (state.rationale.isNotBlank()) CoachNote(state.rationale, Modifier.entrance(1))
}

/**
 * Where the feedback bar scrolls with the plan, a failed confirmation is reported on a line of its
 * own below the plan. The plan does not move, and the line is there after every failure.
 */
@Composable
private fun PinnedConfirmError(state: PreviewUiState.Content, onDismiss: () -> Unit) {
  if (state.confirmError && !state.inProgress) {
    ConfirmErrorRow(onDismiss, Modifier.padding(horizontal = AppTheme.spacing.l))
  }
}

/**
 * Scrolls a new [error] of a low window into view together with the field and its action: the line
 * of the error can push the action below the edge. An error that was already there before a
 * rotation or a restore does not take the owner away from the plan again.
 */
@Composable
private fun rememberReworkErrorInView(
  error: ReworkErrorKind?,
  lowWindow: Boolean,
): BringIntoViewRequester {
  val requester = remember { BringIntoViewRequester() }
  var known by rememberSaveable { mutableStateOf<String?>(null) }
  LaunchedEffect(error) {
    if (error != null && error.name != known && lowWindow) {
      // The line of the error is laid out in this frame; before that the old size would be shown.
      withFrameNanos {}
      requester.bringIntoView()
    }
    known = error?.name
  }
  return requester
}

/** The rework field with its mic and button, shared by the pinned and scrolled layouts. */
@Composable
private fun PreviewFeedback(
  state: PreviewUiState.Content,
  feedbackField: TextFieldState,
  onRework: () -> Unit,
  onDismissConfirmError: () -> Unit,
  onDictate: () -> Unit,
  onCancelRework: (() -> Unit)?,
  timeSource: TimeSource.WithComparableMarks,
  modifier: Modifier = Modifier,
) {
  FeedbackBar(
    reworking = state.reworking,
    error = state.reworkError,
    confirmError = state.confirmError,
    feedbackField = feedbackField,
    onRework = onRework,
    onDismissConfirmError = onDismissConfirmError,
    onCancel = onCancelRework,
    onDictate = onDictate,
    dictationButton = state.dictationButton,
    modelDownloadMb = state.modelDownloadMb,
    modelWaiting = state.modelWaiting,
    timeSource = timeSource,
    modifier = modifier.fillMaxWidth().testTag(PreviewActionTags.REWORK),
  )
}

/** The pinned surface; at large font only the start action remains in it. */
@Composable
private fun PreviewBottomArea(
  state: PreviewUiState.Content,
  onStart: () -> Unit,
  feedbackField: TextFieldState,
  onRework: () -> Unit,
  onDismissConfirmError: () -> Unit,
  onDictate: () -> Unit,
  onCancelRework: (() -> Unit)?,
  timeSource: TimeSource.WithComparableMarks,
  modifier: Modifier = Modifier,
  includeRework: Boolean = true,
  includeConfirmError: Boolean = false,
) {
  // Transparent over the screen's TonalBackground so the scroll-edge fade above this area ends
  // in the same pixels this area starts with; the content colour is kept for its children.
  Surface(
    color = Color.Transparent,
    contentColor = MaterialTheme.colorScheme.onSurface,
    modifier = modifier,
  ) {
    Column(
      Modifier.fillMaxWidth()
        .windowInsetsPadding(
          WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
        ),
    ) {
      if (includeRework) {
        PreviewFeedback(
          state = state,
          feedbackField = feedbackField,
          onRework = onRework,
          onDismissConfirmError = onDismissConfirmError,
          onDictate = onDictate,
          onCancelRework = onCancelRework,
          timeSource = timeSource,
          modifier =
            Modifier.padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.s),
        )
      }
      if (includeConfirmError) PinnedConfirmError(state, onDismissConfirmError)
      PreviewStart(state, onStart, Modifier.padding(horizontal = AppTheme.spacing.l))
    }
  }
}

/** The start action with the reason when it is blocked. */
@Composable
private fun PreviewStart(
  state: PreviewUiState.Content,
  onStart: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier.fillMaxWidth()) {
    if (state.startBlocked) {
      Text(
        text = stringResource(CoreUiR.string.workout_in_progress_first),
        style = MaterialTheme.typography.bodyMedium,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = AppTheme.spacing.xs),
      )
    }
    Button(
      onClick = onStart,
      enabled = !state.startBlocked,
      modifier =
        Modifier.padding(vertical = AppTheme.spacing.m)
          .fillMaxWidth()
          .heightIn(min = AppTheme.sizes.primaryAction),
    ) {
      ButtonIconLabel(
        icon = Icons.Default.PlayArrow,
        label =
          stringResource(
            if (state.inProgress) R.string.preview_continue_workout
            else R.string.preview_start_workout,
          ),
        style = MaterialTheme.typography.titleMedium,
      )
    }
  }
}

@Composable
private fun CoachNote(rationale: String, modifier: Modifier = Modifier) {
  Surface(
    color = MaterialTheme.colorScheme.primaryContainer,
    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    shape = MaterialTheme.shapes.extraLarge,
    modifier = modifier,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(AppTheme.spacing.l),
      horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.l),
    ) {
      ShapedIcon(
        icon = Icons.Default.Person,
        shape = MaterialShapes.Cookie9Sided,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
      )
      Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
        Text(
          text = stringResource(R.string.preview_coach_note),
          style = MaterialTheme.typography.titleMedium,
        )
        Text(text = rationale, style = MaterialTheme.typography.bodyLarge)
      }
    }
  }
}

@Composable
private fun TimerSegment(onClick: (() -> Unit)?) {
  Column(
    modifier =
      Modifier.fillMaxWidth()
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.m),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
  ) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        AppIcons.Stopwatch,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
      Text(
        text = stringResource(R.string.preview_timer),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.weight(1f),
      )
      Icon(
        Icons.Default.Edit,
        contentDescription = stringResource(R.string.preview_edit_timer),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun BlockIsland(
  block: BlockUi,
  currentIndex: Int,
  onItemClick: (block: Int, item: Int) -> Unit,
  onTimerClick: (block: Int) -> Unit,
  onAddItem: (block: Int) -> Unit,
  onConfirmSuggestion: (block: Int, item: Int) -> Unit,
  modifier: Modifier = Modifier,
  editable: Boolean = true,
) {
  val timer = timerParts(block.format, block.timer)
  val state =
    when {
      block.completed -> BlockHeaderState.Completed
      block.locked -> BlockHeaderState.Locked
      block.index == currentIndex -> BlockHeaderState.UpNext
      else -> BlockHeaderState.Upcoming
    }
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
    BlockHeader(
      kind = block.kind,
      format = block.format,
      timerParts = timer,
      state = state,
    )
    IslandGroup(title = null) {
      if (timer.isNotEmpty()) {
        row("timer:${block.index}") {
          TimerSegment(
            onClick =
              if (block.locked || !editable) null
              else {
                { onTimerClick(block.index) }
              },
          )
        }
      }
      block.items.forEach { item ->
        row("item:${block.index}:${item.index}") {
          ItemLine(block, item, onItemClick, onConfirmSuggestion, editable)
        }
      }
      if (editable) {
        row("add:${block.index}") {
          val addDescription =
            stringResource(R.string.preview_add_exercise_description, block.index + 1)
          IslandRow(
            headline = stringResource(R.string.preview_add_exercise),
            modifier = Modifier.semantics { contentDescription = addDescription },
            // The figure starts where the exercise names above start, so the row keeps their edge.
            leadingContent = {
              ShapedIcon(Icons.Default.Add, modifier = Modifier.islandRowAnchor())
            },
            onClick =
              if (block.locked) null
              else {
                { onAddItem(block.index) }
              },
          )
        }
      }
    }
  }
}

@Composable
private fun ItemLine(
  block: BlockUi,
  item: ItemUi,
  onItemClick: (block: Int, item: Int) -> Unit,
  onConfirmSuggestion: (block: Int, item: Int) -> Unit,
  editable: Boolean = true,
) {
  val dose = doseParts(item.item)
  IslandRow(
    headline = item.name,
    headlineStyle = MaterialTheme.typography.titleMedium,
    supporting = if (item.suggestion) stringResource(R.string.preview_suggested_by_coach) else null,
    supportingContent =
      if (dose.isEmpty() && item.nameEnglish == null && !item.suggestion) null
      else {
        {
          Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
            if (item.nameEnglish != null) {
              Text(
                item.nameEnglish.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
            if (dose.isNotEmpty()) DoseChipRow(dose)
            // The action owns its line: a trailing button took half the row at normal font and
            // squeezed the name into mid-word breaks at double font (audit of 11 December).
            if (item.suggestion) {
              Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                  onClick = { onConfirmSuggestion(block.index, item.index) },
                  enabled = !block.locked && editable,
                  modifier = Modifier.heightIn(min = AppTheme.sizes.touchTarget),
                ) {
                  Text(stringResource(R.string.preview_add_to_catalog))
                }
              }
            }
          }
        }
      },
    // A locked block is read-only, but its exercises still open their technique (#608).
    onClick = { onItemClick(block.index, item.index) },
  )
}

private fun planItem(exerciseId: String? = null, suggested: String? = null) =
  Item(
    exerciseId = exerciseId,
    newExercise =
      suggested?.let {
        NewExercise(it, MovementPattern.Core, emptyList(), "Bodyweight movement")
      },
    sets = 3,
    reps = 8,
    timeSec = null,
    distanceM = null,
    calories = null,
    load = null,
    restSec = null,
    note = null,
  )

private val previewPlan =
  WorkoutPlan(
    title = PREVIEW_PLAN_TITLE,
    rationale = "Push and pull in balance, with a short interval finisher.",
    estimatedMinutes = 45,
    blocks =
      listOf(
        Block(
          kind = BlockKind.Warmup,
          format = BlockFormat.Flow,
          timer = TimerSpec(null, null, null, null, null, null),
          items = listOf(planItem("cat_cow"), planItem(suggested = "Bird dog")),
          note = null,
        ),
      ),
  )

@Preview
@Composable
private fun WorkoutPreviewScreenPreview() {
  val blocks = PlanUiMapper.map(previewPlan, mapOf("cat_cow" to "Cat cow"), emptySet(), emptySet())
  AppTheme {
    Surface {
      WorkoutPreviewScreen(
        PreviewUiState.Content(
          title = previewPlan.title,
          rationale = previewPlan.rationale,
          estimatedMinutes = previewPlan.estimatedMinutes,
          blocks = blocks,
          feedback = "",
          reworking = false,
          reworkError = null,
        ),
        {},
        {},
        { _, _ -> },
        {},
        {},
        { _, _ -> },
        rememberTextFieldState(),
        {},
        {},
      )
    }
  }
}
