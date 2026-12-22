package com.nullnumber1.aifit.features.history.vm

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.HistoryView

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

@Preview(name = "History route, progress view")
@Composable
private fun HistoryRoutePreview() {
  val listViewModel = remember {
    HistoryListViewModel(FakeWorkouts(listOf(completedWorkout)), historyZone)
  }
  val progressViewModel = remember {
    ProgressViewModel(
      FakeWorkouts(listOf(completedWorkout, completedWorkout.copy(id = "w2"))),
      FakeCatalog(),
      zone = historyZone,
    )
  }
  AppTheme {
    Surface {
      HistoryRoute(
        viewModel = listViewModel,
        progressViewModel = progressViewModel,
        view = HistoryView.Progress,
        onViewChange = {},
        onOpen = {},
      )
    }
  }
}
