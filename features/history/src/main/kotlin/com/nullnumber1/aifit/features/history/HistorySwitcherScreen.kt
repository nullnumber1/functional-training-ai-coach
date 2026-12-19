package com.nullnumber1.aifit.features.history

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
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
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import com.nullnumber1.aifit.core.ui.component.TonalBackground
import com.nullnumber1.aifit.core.ui.component.TonalBackgroundGeometry
import com.nullnumber1.aifit.core.ui.component.fadeOverflowToBackground
import com.nullnumber1.aifit.core.ui.component.rememberTonalBackgroundPainter
import com.nullnumber1.aifit.core.ui.technique.TechniqueContent
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.list.HistoryListContent
import com.nullnumber1.aifit.features.history.list.HistoryListUiState
import com.nullnumber1.aifit.features.history.list.sampleHistoryRows
import com.nullnumber1.aifit.features.history.progress.ProgressContent
import com.nullnumber1.aifit.features.history.progress.ProgressUiState
import com.nullnumber1.aifit.features.history.progress.sampleProgress
import kotlin.math.roundToInt

/** Marks the scroll viewport whose top edge is faded under the pinned switch. */
internal const val HISTORY_SCROLL_VIEWPORT_TAG = "history_scroll_viewport"

/** Marks the pinned switch: the container the top fade must end in. */
internal const val HISTORY_SWITCH_TAG = "history_switch"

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
  techniqueOf: (suspend (String, String) -> TechniqueContent?)? = null,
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
            Modifier.padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.s)
              .testTag(HISTORY_SWITCH_TAG),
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
                techniqueOf = techniqueOf,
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
 * The [LargeFlexibleTopAppBar] layout with one readable title at every collapse offset (#501).
 *
 * M3 composes the title in both rows and cross-fades the copies: a half-collapsed bar drew a faded
 * collapsed title above an expanded title whose top was cut by its shrinking row, and the collapsed
 * copy stays nearly transparent until the bar is almost collapsed. Here the M3 copies are drawn
 * only at their own end of the range, at rest and fully collapsed, so both ends look exactly as in
 * [LargeFlexibleTopAppBar]. In between a single [MovingHistoryTitle] is drawn: it moves and scales
 * from the expanded copy to the collapsed one, using the positions M3 gave them, and stays inside
 * the bar, so no row edge cuts it.
 */
@Composable
internal fun HistoryTopBar(scrollBehavior: TopAppBarScrollBehavior) {
  val state = scrollBehavior.state
  val geometry = remember { TitleGeometry() }
  val colors =
    TopAppBarDefaults.topAppBarColors(
      containerColor = Color.Transparent,
      // The collapsed bar keeps the TonalBackground, like the pinned switch below it, so the
      // two form one surface and the content fade ends on the pixels behind the bar (#396).
      scrolledContainerColor = Color.Transparent,
    )
  Box(
    modifier =
      Modifier.testTag(HISTORY_TOP_BAR_TAG).onGloballyPositioned {
        geometry.bar = it.positionInRoot()
      },
  ) {
    TwoRowsTopAppBar(
      title = { expanded ->
        if (expanded) ExpandedTitleCopy(state, geometry) else CollapsedTitleCopy(state, geometry)
      },
      collapsedHeight = TopAppBarDefaults.LargeAppBarCollapsedHeight,
      expandedHeight = TopAppBarDefaults.LargeFlexibleAppBarWithoutSubtitleExpandedHeight,
      colors = colors,
      scrollBehavior = scrollBehavior,
    )
    MovingHistoryTitle(state, geometry, colors.titleContentColor, Modifier.matchParentSize())
  }
}

/** Where M3 placed the two title copies, in root coordinates; written after every layout. */
@Stable
private class TitleGeometry {
  var bar by mutableStateOf(Offset.Zero)
  var expanded by mutableStateOf(Rect.Zero)
  var collapsed by mutableStateOf(Rect.Zero)
}

@Composable
private fun ExpandedTitleCopy(state: TopAppBarState, geometry: TitleGeometry) {
  val atRest by remember(state) { derivedStateOf { state.collapsedFraction == 0f } }
  // M3 pads the large title 28 dp below the baseline (LargeTitleBottomPadding in AppBar.kt);
  // TwoRowsTopAppBar leaves that to the title.
  val bottomPadding = AppTheme.spacing.xl + AppTheme.spacing.xs
  ProvideTextStyle(MaterialTheme.typography.displaySmall) {
    Text(
      text = stringResource(R.string.history_title),
      modifier =
        Modifier.largeTitleBottomPadding(bottomPadding, LargeFlexibleTitleRowHeight)
          .onGloballyPositioned { geometry.expanded = it.boundsUnclipped() }
          .then(if (atRest) Modifier else Modifier.graphicsLayer { alpha = 0f }),
    )
  }
}

@Composable
private fun CollapsedTitleCopy(state: TopAppBarState, geometry: TitleGeometry) {
  val collapsed by remember(state) { derivedStateOf { state.collapsedFraction == 1f } }
  Text(
    text = stringResource(R.string.history_title),
    modifier =
      Modifier.onGloballyPositioned { geometry.collapsed = it.boundsUnclipped() }
        .then(if (collapsed) Modifier else Modifier.graphicsLayer { alpha = 0f }),
  )
}

/**
 * The only title drawn while the bar is between rest and fully collapsed. It is the expanded copy
 * moved from its place at rest to the collapsed copy's place and scaled to its height, linearly in
 * the collapse fraction. Both ends lie inside the bar and the bar shrinks linearly too, so the
 * title never leaves it. Position and scale are read while drawing: scrolling neither recomposes
 * nor remeasures anything.
 */
@Composable
private fun MovingHistoryTitle(
  state: TopAppBarState,
  geometry: TitleGeometry,
  color: Color,
  modifier: Modifier = Modifier,
) {
  val moving by
    remember(state) {
      derivedStateOf { state.collapsedFraction > 0f && state.collapsedFraction < 1f }
    }
  if (!moving) return
  Box(modifier) {
    ProvideTextStyle(MaterialTheme.typography.displaySmall) {
      Text(
        text = stringResource(R.string.history_title),
        color = color,
        modifier =
          Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
            // The M3 copies keep the title semantics; this one only draws.
            .clearAndSetSemantics {}
            .graphicsLayer {
              val fraction = state.collapsedFraction
              val expanded = geometry.expanded
              val collapsed = geometry.collapsed
              // The expanded row shrinks by the rounded height offset and keeps its title at its
              // bottom, so the copy's place at rest is its current place minus that offset.
              val restTop = expanded.top - state.heightOffset.roundToInt()
              val collapsedScale =
                if (expanded.height > 0f) collapsed.height / expanded.height else 1f
              val scale = lerp(1f, collapsedScale, fraction)
              transformOrigin = TransformOrigin(0f, 0f)
              scaleX = scale
              scaleY = scale
              translationX = lerp(expanded.left, collapsed.left, fraction) - geometry.bar.x
              translationY = lerp(restTop, collapsed.top, fraction) - geometry.bar.y
            },
      )
    }
  }
}

private val LargeFlexibleTitleRowHeight =
  TopAppBarDefaults.LargeFlexibleAppBarWithoutSubtitleExpandedHeight -
    TopAppBarDefaults.LargeAppBarCollapsedHeight

/** Bounds in root coordinates, not clipped by the shrinking row the copy sits in. */
private fun LayoutCoordinates.boundsUnclipped(): Rect = Rect(positionInRoot(), size.toSize())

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
