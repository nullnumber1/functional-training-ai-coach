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
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.lerp
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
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
import kotlin.math.roundToInt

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

/** Marks the top bar so layout tests can measure a title against it. */
internal const val HISTORY_TOP_BAR_TAG = "history_top_bar"

/** The M3 row copies of the title and the single title drawn between them. */
internal const val HISTORY_TITLE_EXPANDED_TAG = "history_title_expanded"
internal const val HISTORY_TITLE_COLLAPSED_TAG = "history_title_collapsed"
internal const val HISTORY_TITLE_TAG = "history_title"

/**
 * The expanded title copy is the one M3 gives a bigger text style than the collapsed copy. The
 * exact sizes come from the theme, so only their order is fixed here.
 */
private const val EXPANDED_TITLE_MIN_FONT_SIZE = 30f

/** Part of the collapse over which the M3 copies hand over to [HistoryTitle]. */
private const val TITLE_HANDOFF = 0.05f

/**
 * A large top app bar with exactly one title at every scroll offset. M3 composes the title slot in
 * both rows: the expanded copy fades out while the collapsed copy fades in, so a half-collapsed bar
 * draws the title twice and clips the expanded one to its shrinking row. Each M3 copy is kept only
 * at the end of its range, and [HistoryTitle] draws the title in between.
 */
@Composable
private fun HistoryTopBar(scrollBehavior: TopAppBarScrollBehavior) {
  val fraction = scrollBehavior.state.collapsedFraction
  Layout(
    content = {
      LargeFlexibleTopAppBar(
        title = { HistoryBarTitle(fraction) },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            // The collapsed bar keeps the TonalBackground, like the pinned switch below it, so
            // the two form one surface and the content fade ends on the pixels behind it (#396).
            scrolledContainerColor = Color.Transparent,
          ),
        scrollBehavior = scrollBehavior,
      )
      if (fraction > TITLE_HANDOFF && fraction < 1f) {
        HistoryTitle(fraction, Modifier.fillMaxSize())
      }
    },
    modifier = Modifier.testTag(HISTORY_TOP_BAR_TAG),
  ) { measurables, constraints ->
    val bar = measurables.first().measure(constraints)
    val title = measurables.getOrNull(1)?.measure(Constraints.fixed(bar.width, bar.height))
    layout(bar.width, bar.height) {
      bar.placeRelative(0, 0)
      title?.placeRelative(0, 0)
    }
  }
}

/** One M3 row copy: the large title only while it fits, the collapsed one only when collapsed. */
@Composable
private fun HistoryBarTitle(fraction: Float) {
  val expandedCopy = LocalTextStyle.current.fontSize.value >= EXPANDED_TITLE_MIN_FONT_SIZE
  val title = stringResource(R.string.history_title)
  when {
    expandedCopy && fraction <= TITLE_HANDOFF -> {
      val fade = 1f - fraction / TITLE_HANDOFF
      Text(
        text = title,
        modifier =
          Modifier.testTag(HISTORY_TITLE_EXPANDED_TAG)
            .then(
              // Leaving the modifier out at rest keeps the golden pixels identical.
              if (fade < 1f) Modifier.graphicsLayer { alpha = fade } else Modifier,
            ),
      )
    }
    !expandedCopy && fraction >= 1f ->
      Text(text = title, modifier = Modifier.testTag(HISTORY_TITLE_COLLAPSED_TAG))
  }
}

/**
 * The single title between the two M3 copies: its style shrinks from the expanded one to the
 * collapsed one and its position moves from the bottom of the bar to the collapsed row as the bar
 * collapses. It never leaves the bar, so no letters are cut by a hard edge.
 */
@Composable
private fun HistoryTitle(fraction: Float, modifier: Modifier = Modifier) {
  val title = stringResource(R.string.history_title)
  val style =
    lerp(MaterialTheme.typography.displaySmall, MaterialTheme.typography.titleLarge, fraction)
  val titleAlpha = ((fraction - TITLE_HANDOFF) / TITLE_HANDOFF).coerceIn(0f, 1f)
  val expandedHeight = TopAppBarDefaults.LargeFlexibleAppBarWithoutSubtitleExpandedHeight
  val collapsedHeight = TopAppBarDefaults.LargeAppBarCollapsedHeight
  val startInset = AppTheme.spacing.l
  val bottomInset = AppTheme.spacing.s
  Layout(
    content = {
      Text(
        text = title,
        style = style,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag(HISTORY_TITLE_TAG).graphicsLayer { this.alpha = titleAlpha },
      )
    },
    modifier = modifier,
  ) { measurables, constraints ->
    val gutter = startInset.roundToPx()
    val placeable =
      measurables
        .single()
        .measure(
          constraints.copy(
            minWidth = 0,
            minHeight = 0,
            maxWidth = (constraints.maxWidth - 2 * gutter).coerceAtLeast(0),
          ),
        )
    val contentHeight =
      (expandedHeight.toPx() + (collapsedHeight.toPx() - expandedHeight.toPx()) * fraction)
        .roundToInt()
    // The bar is as tall as its inset plus the current content height; only the inset is unknown.
    val insetTop = (constraints.maxHeight - contentHeight).coerceAtLeast(0)
    val expandedTop = constraints.maxHeight - placeable.height - bottomInset.roundToPx()
    val collapsedTop = insetTop + (collapsedHeight.roundToPx() - placeable.height) / 2
    val lowest = (constraints.maxHeight - placeable.height).coerceAtLeast(insetTop)
    val top =
      (expandedTop + (collapsedTop - expandedTop) * fraction).coerceIn(
        insetTop.toFloat(),
        lowest.toFloat(),
      )
    layout(constraints.maxWidth, constraints.maxHeight) {
      placeable.placeRelative(gutter, top.roundToInt())
    }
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
