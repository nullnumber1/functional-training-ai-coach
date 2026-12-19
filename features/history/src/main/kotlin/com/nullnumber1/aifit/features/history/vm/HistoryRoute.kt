package com.nullnumber1.aifit.features.history.vm

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.core.ui.label.rememberAppDateFormatter
import com.nullnumber1.aifit.features.history.HistorySwitcherScreen
import com.nullnumber1.aifit.features.history.HistoryView
import com.nullnumber1.aifit.features.history.R

/**
 * Connected History destination: both views live on one route, so switching a segment never pushes
 * a screen. The host owns [view] to reset it when the History tab is reselected and to let system
 * back fall through to the tab once the Workouts view is active.
 */
@Composable
fun HistoryRoute(
  viewModel: HistoryListViewModel,
  progressViewModel: ProgressViewModel,
  view: HistoryView,
  onViewChange: (HistoryView) -> Unit,
  onOpen: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val listState by viewModel.state.collectAsStateWithLifecycle()
  val progressState by progressViewModel.state.collectAsStateWithLifecycle()
  val formatter = rememberAppDateFormatter()
  LaunchedEffect(formatter) { progressViewModel.setDateFormatter(formatter) }
  val formatLabels =
    BlockFormat.entries.associate { format -> format to stringResource(format.labelRes()) }
  HistorySwitcherScreen(
    view = view,
    onSelectView = onViewChange,
    listState = listState,
    progressState =
      progressState.toUiState(
        formatLabels,
        unknownExercise = stringResource(R.string.progress_unknown_exercise),
      ),
    onOpen = onOpen,
    onSelectExercise = progressViewModel::selectExercise,
    onRetryLoad = progressViewModel::retryLoad,
    modifier = modifier,
    techniqueOf = { id, name -> progressViewModel.techniqueContent(id, name) },
  )
}
