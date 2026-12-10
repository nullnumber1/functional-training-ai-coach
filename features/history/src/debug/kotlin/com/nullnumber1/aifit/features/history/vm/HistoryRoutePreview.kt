package com.nullnumber1.aifit.features.history.vm

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.theme.AppTheme

@Preview(name = "History list route")
@Composable
private fun HistoryListRoutePreview() {
  val viewModel = remember {
    HistoryListViewModel(FakeWorkouts(listOf(completedWorkout)), historyZone)
  }
  AppTheme {
    Surface { HistoryListRoute(viewModel, onOpen = {}, onOpenProgress = {}) }
  }
}

@Preview(name = "History detail route")
@Composable
private fun HistoryDetailRoutePreview() {
  val viewModel = remember {
    HistoryDetailViewModel(
      completedWorkout.id,
      FakeWorkouts(listOf(completedWorkout)),
      FakeCatalog(),
      historyZone,
    )
  }
  AppTheme {
    Surface { HistoryDetailRoute(viewModel, onBack = {}) }
  }
}

@Preview(name = "Progress route")
@Composable
private fun ProgressRoutePreview() {
  val viewModel = remember {
    ProgressViewModel(
      FakeWorkouts(listOf(completedWorkout, completedWorkout.copy(id = "w2"))),
      FakeCatalog(),
      zone = historyZone,
    )
  }
  AppTheme {
    Surface { ProgressRoute(viewModel, onBack = {}) }
  }
}
