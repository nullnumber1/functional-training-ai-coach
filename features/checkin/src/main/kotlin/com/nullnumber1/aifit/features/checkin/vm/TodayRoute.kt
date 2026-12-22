package com.nullnumber1.aifit.features.checkin.vm

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.checkin.today.TodayScreen
import java.time.ZoneId
import kotlin.time.Clock

/** Stateful host of [TodayScreen]; navigation is delivered as one-off events. */
@Composable
fun TodayRoute(
  viewModel: TodayViewModel,
  onOpenPreview: (String, Int?) -> Unit,
  onOpenRun: (String) -> Unit,
  onCheckin: () -> Unit,
  onOpenSettings: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.state.collectAsStateWithLifecycle()

  // The ViewModel lives on after a tab switch, but the screen does not: keep generation running and
  // let it decide at completion time whether an automatic navigation is still wanted.
  DisposableEffect(viewModel) {
    viewModel.isActive = true
    onDispose { viewModel.isActive = false }
  }

  LaunchedEffect(viewModel) {
    viewModel.events.collect { event ->
      when (event) {
        is TodayEvent.OpenPreview -> onOpenPreview(event.id, event.blockIndex)
        is TodayEvent.OpenRun -> onOpenRun(event.id)
      }
    }
  }

  TodayScreen(
    state = state,
    onOpenNext = viewModel::openNext,
    onOpenWorkout = { viewModel.openPreview() },
    onOpenBlock = { blockIndex -> viewModel.openPreview(blockIndex) },
    onCheckin = onCheckin,
    onGenerateWithoutCheckin = viewModel::generateWithoutCheckin,
    onOpenSettings = onOpenSettings,
    onRetry = viewModel::retry,
    onRetryLoad = viewModel::retryLoad,
    onCancel = viewModel::cancel,
    onDismissError = viewModel::dismissError,
    onStartRun = viewModel::openRunSheet,
    onSelectRunPlace = viewModel::selectRunPlace,
    onConfirmRun = viewModel::startRun,
    onDismissRun = viewModel::closeRunSheet,
    onRetryRunPlaces = viewModel::retryLoad,
    onOpenRunSettings = onOpenSettings,
    modifier = modifier,
  )
}

private val previewTodayViewModel =
  TodayViewModel(
    workouts = PreviewWorkouts,
    settings = PreviewSettings,
    generator = PreviewGenerator,
    clock = Clock.System,
    zone = ZoneId.of("UTC"),
  )

@Preview
@Composable
private fun TodayRoutePreview() {
  AppTheme {
    Surface {
      TodayRoute(
        viewModel = previewTodayViewModel,
        onOpenPreview = { _, _ -> },
        onOpenRun = {},
        onCheckin = {},
        onOpenSettings = {},
      )
    }
  }
}
