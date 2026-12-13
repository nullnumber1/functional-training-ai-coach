package com.nullnumber1.aifit.features.history

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.component.TonalBackground
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.list.HistoryListContent
import com.nullnumber1.aifit.features.history.list.HistoryListUiState
import com.nullnumber1.aifit.features.history.list.sampleHistoryRows
import com.nullnumber1.aifit.features.history.progress.ProgressContent
import com.nullnumber1.aifit.features.history.progress.ProgressUiState
import com.nullnumber1.aifit.features.history.progress.sampleProgress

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
  BackHandler(enabled = view == HistoryView.Progress) { onSelectView(HistoryView.Workouts) }
  TonalBackground(modifier = modifier.fillMaxSize()) {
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
        when (view) {
          HistoryView.Workouts ->
            HistoryListContent(
              state = listState,
              onOpen = onOpen,
              listState = listScrollState,
              scrollConnection = scrollBehavior.nestedScrollConnection,
              modifier = Modifier.fillMaxSize(),
            )
          HistoryView.Progress ->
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

@Composable
private fun HistoryTopBar(scrollBehavior: TopAppBarScrollBehavior) {
  LargeFlexibleTopAppBar(
    title = { Text(stringResource(R.string.history_title)) },
    colors =
      TopAppBarDefaults.topAppBarColors(
        containerColor = Color.Transparent,
        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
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
