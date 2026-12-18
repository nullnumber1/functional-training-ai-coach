package com.nullnumber1.aifit.features.history

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.TopAppBarState
import androidx.compose.material3.TwoRowsTopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import com.nullnumber1.aifit.core.ui.component.TonalBackground
import com.nullnumber1.aifit.core.ui.component.TonalBackgroundGeometry
import com.nullnumber1.aifit.core.ui.component.fadeOverflowToBackground
import com.nullnumber1.aifit.core.ui.component.rememberTonalBackgroundPainter
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.list.HistoryListContent
import com.nullnumber1.aifit.features.history.list.HistoryListUiState
import com.nullnumber1.aifit.features.history.list.sampleHistoryRows
import com.nullnumber1.aifit.features.history.progress.ProgressContent
import com.nullnumber1.aifit.features.history.progress.ProgressUiState
import com.nullnumber1.aifit.features.history.progress.sampleProgress

/** Marks the scroll viewport whose top edge is faded under the pinned switch. */
internal const val HISTORY_SCROLL_VIEWPORT_TAG = "history_scroll_viewport"

/**
 * Both views of workout history share one destination, one top bar and one switch. Selecting a
 * segment only replaces the content below the switch: the title stays "History", no navigation icon
 * appears and the switch keeps its position.
 *
 * Scroll states are hoisted here because this composable stays in the composition while the active
 * view changes. Back from [HistoryView.Progress] returns to [HistoryView.Workouts] without touching
 * the navigation stack; a second back is handled by the navigation host as back from the tab.
 */
@Composable
fun HistorySwitcherScreen(
  view: HistoryView,
  onSelectView: (HistoryView) -> Unit,
  listState: HistoryListUiState,
  progressState: ProgressUiState,
  onOpen: (String) -> Unit,
  onSelectExercise: (String) -> Unit,
  onRetryLoad: () -> Unit,
  modifier: Modifier = Modifier,
  listScrollState: LazyListState = rememberLazyListState(),
  progressScrollState: ScrollState = rememberScrollState(),
) {
  val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
  var backgroundGeometry by remember {
    mutableStateOf(TonalBackgroundGeometry(Size.Zero, Offset.Zero))
  }
  val backgroundPainter = rememberTonalBackgroundPainter()
  var viewportOrigin by remember { mutableStateOf(Offset.Zero) }
  BackHandler(enabled = view == HistoryView.Progress) { onSelectView(HistoryView.Workouts) }
  TonalBackground(modifier = modifier.fillMaxSize(), onGeometry = { backgroundGeometry = it }) {
    Scaffold(
      containerColor = Color.Transparent,
      topBar = { HistoryTopBar(scrollBehavior) },
    ) { padding ->
      Column(modifier = Modifier.padding(padding).fillMaxSize()) {
        HistoryViewSwitch(
          selected = view,
          workoutCount = (listState as? HistoryListUiState.Content)?.rows?.size,
          onSelect = onSelectView,
          modifier =
            Modifier.padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.s),
        )
        // The fade wraps the viewport, not the scrolling content: its bounds must be the visible
        // edge, otherwise the gradient lands below the clipped row. Content scrolls under the
        // pinned switch, so it fades into the same TonalBackground the switch is drawn on (#311).
        val fade =
          Modifier.fillMaxSize().testTag(HISTORY_SCROLL_VIEWPORT_TAG).onGloballyPositioned {
            viewportOrigin = it.positionInWindow()
          }
        when (view) {
          HistoryView.Workouts ->
            Box(
              modifier =
                fade.fadeOverflowToBackground(
                  listScrollState.canScrollBackward,
                  backgroundPainter,
                  backgroundGeometry.size,
                  viewportOrigin - backgroundGeometry.origin,
                  fromTop = true,
                ),
            ) {
              HistoryListContent(
                state = listState,
                onOpen = onOpen,
                listState = listScrollState,
                scrollConnection = scrollBehavior.nestedScrollConnection,
                modifier = Modifier.fillMaxSize(),
              )
            }
          HistoryView.Progress ->
            Box(
              modifier =
                fade.fadeOverflowToBackground(
                  progressScrollState.canScrollBackward,
                  backgroundPainter,
                  backgroundGeometry.size,
                  viewportOrigin - backgroundGeometry.origin,
                  fromTop = true,
                ),
            ) {
              ProgressContent(
                state = progressState,
                onSelectExercise = onSelectExercise,
                scrollConnection = scrollBehavior.nestedScrollConnection,
                scrollState = progressScrollState,
                onRetryLoad = onRetryLoad,
                modifier = Modifier.fillMaxSize(),
              )
            }
        }
      }
    }
  }
}

/** Marks the History top bar, so tests can capture the collapsing header. */
internal const val HISTORY_TOP_BAR_TAG = "history_top_bar"

/**
 * Collapse fraction at which the title moves from the expanded row to the collapsed one. M3 moves
 * the title semantics between the rows at the same point.
 */
private const val TITLE_SWAP_FRACTION = 0.5f

/**
 * The [LargeFlexibleTopAppBar] layout with one visible title at every collapse offset (#501).
 *
 * M3 composes the title in both rows and cross-fades the copies, so a half-collapsed bar drew a
 * faded collapsed title above an expanded title whose top was cut by its shrinking row. Here the
 * expanded copy is the only one drawn until [TITLE_SWAP_FRACTION], and the collapsed copy the only
 * one from there on. The expanded copy fades to nothing by that point and its letters dissolve at
 * the edge of its row instead of being cut by it.
 */
@Composable
internal fun HistoryTopBar(scrollBehavior: TopAppBarScrollBehavior) {
  val state = scrollBehavior.state
  TwoRowsTopAppBar(
    title = { expanded ->
      if (expanded) {
        ExpandedHistoryTitle(state, rowHeight = LargeFlexibleTitleRowHeight)
      } else {
        CollapsedHistoryTitle(state)
      }
    },
    modifier = Modifier.testTag(HISTORY_TOP_BAR_TAG),
    collapsedHeight = TopAppBarDefaults.LargeAppBarCollapsedHeight,
    expandedHeight = TopAppBarDefaults.LargeFlexibleAppBarWithoutSubtitleExpandedHeight,
    colors =
      TopAppBarDefaults.topAppBarColors(
        containerColor = Color.Transparent,
        // The collapsed bar keeps the TonalBackground, like the pinned switch below it, so the
        // two form one surface and the content fade ends on the pixels behind the bar (#396).
        scrolledContainerColor = Color.Transparent,
      ),
    scrollBehavior = scrollBehavior,
  )
}

private val LargeFlexibleTitleRowHeight =
  TopAppBarDefaults.LargeFlexibleAppBarWithoutSubtitleExpandedHeight -
    TopAppBarDefaults.LargeAppBarCollapsedHeight

/** Alpha of the expanded title: full at rest, none from [TITLE_SWAP_FRACTION]. */
private fun expandedTitleAlpha(collapsedFraction: Float): Float =
  (1f - collapsedFraction / TITLE_SWAP_FRACTION).coerceIn(0f, 1f)

@Composable
private fun ExpandedHistoryTitle(state: TopAppBarState, rowHeight: Dp) {
  // Recomposes only when the bar leaves or reaches rest; the alpha and the clipped edge are read
  // while drawing, so scrolling neither recomposes nor remeasures the bar. At rest the title is
  // drawn without a layer, exactly as LargeFlexibleTopAppBar draws it.
  val collapsing by remember(state) { derivedStateOf { state.collapsedFraction > 0f } }
  val hiddenTop = remember { mutableFloatStateOf(0f) }
  val fade = with(LocalDensity.current) { AppTheme.spacing.xl.toPx() }
  // M3 pads the large title 28 dp below the baseline (LargeTitleBottomPadding in AppBar.kt);
  // TwoRowsTopAppBar leaves that to the title.
  val bottomPadding = AppTheme.spacing.xl + AppTheme.spacing.xs
  ProvideTextStyle(MaterialTheme.typography.displaySmall) {
    Text(
      text = stringResource(R.string.history_title),
      modifier =
        Modifier.largeTitleBottomPadding(bottomPadding, rowHeight)
          .then(
            if (collapsing) {
              Modifier.onGloballyPositioned { hiddenTop.floatValue = it.clippedTop() }
                .dissolveAtRowEdge(
                  alpha = { expandedTitleAlpha(state.collapsedFraction) },
                  edge = { hiddenTop.floatValue },
                  fade = fade,
                )
            } else {
              Modifier
            },
          ),
    )
  }
}

@Composable
private fun CollapsedHistoryTitle(state: TopAppBarState) {
  val shown by
    remember(state) {
      derivedStateOf { state.collapsedFraction >= TITLE_SWAP_FRACTION }
    }
  Text(
    text = stringResource(R.string.history_title),
    // Hidden, the copy keeps its size, so the collapsed row is measured as before.
    modifier = if (shown) Modifier else Modifier.graphicsLayer { alpha = 0f },
  )
}

/**
 * Pads the large title below its baseline the way M3 pads it in [LargeFlexibleTopAppBar]: up to
 * [padding] from the baseline, but never making the title taller than its row.
 */
private fun Modifier.largeTitleBottomPadding(padding: Dp, rowHeight: Dp): Modifier =
  layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val baseline = placeable[LastBaseline].takeIf { it != AlignmentLine.Unspecified } ?: 0
    val fromBaseline = padding.roundToPx() - (placeable.height - baseline)
    val room = (rowHeight.roundToPx() - placeable.height).coerceAtLeast(0)
    val bottom = fromBaseline.coerceIn(0, room)
    layout(placeable.width, placeable.height + bottom) { placeable.place(0, 0) }
  }

/** Pixels at the top of this node hidden by the bounds of its ancestors (its row clips it). */
private fun LayoutCoordinates.clippedTop(): Float {
  val visible = boundsInRoot()
  return if (visible.height > 0f) visible.top - positionInRoot().y else size.height.toFloat()
}

/**
 * Draws the content at [alpha] and dissolves it over [fade] pixels below [edge], the line where its
 * row clips it, so no letter is cut by a hard edge.
 */
private fun Modifier.dissolveAtRowEdge(
  alpha: () -> Float,
  edge: () -> Float,
  fade: Float,
): Modifier = graphicsLayer {
  compositingStrategy = CompositingStrategy.Offscreen
  this.alpha = alpha()
}
  .drawWithContent {
    drawContent()
    val top = edge()
    if (top > 0f) {
      drawRect(
        // DstIn keeps the content by the mask's alpha only; the mask colour is irrelevant.
        brush =
          Brush.verticalGradient(
            listOf(Color.Transparent, Color.Transparent.copy(alpha = 1f)),
            startY = top,
            endY = top + fade,
          ),
        blendMode = BlendMode.DstIn,
      )
    }
  }

@Preview(name = "History switcher, workouts")
@Composable
private fun WorkoutsSwitcherPreview() {
  AppTheme {
    HistorySwitcherScreen(
      view = HistoryView.Workouts,
      onSelectView = {},
      listState = HistoryListUiState.Content(sampleHistoryRows),
      progressState = sampleProgress,
      onOpen = {},
      onSelectExercise = {},
      onRetryLoad = {},
    )
  }
}

@Preview(name = "History switcher, progress")
@Composable
private fun ProgressSwitcherPreview() {
  AppTheme {
    HistorySwitcherScreen(
      view = HistoryView.Progress,
      onSelectView = {},
      listState = HistoryListUiState.Content(sampleHistoryRows),
      progressState = sampleProgress,
      onOpen = {},
      onSelectExercise = {},
      onRetryLoad = {},
    )
  }
}
