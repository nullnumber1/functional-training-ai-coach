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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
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
              )
            }
        }
      }
    }
  }
}

@Composable
private fun HistoryTopBar(scrollBehavior: TopAppBarScrollBehavior) {
  LargeFlexibleTopAppBar(
    title = { Text(stringResource(R.string.history_title)) },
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
