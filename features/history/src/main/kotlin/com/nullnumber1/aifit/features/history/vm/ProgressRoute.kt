package com.nullnumber1.aifit.features.history.vm

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.ui.label.AppDateFormatter
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.features.history.progress.ProgressScreen

/** Connected progress screen (F13); navigation is owner-driven, so no one-shot event is needed. */
@Composable
fun ProgressRoute(
  viewModel: ProgressViewModel,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val locale = LocalConfiguration.current.locales[0]
  val formatter = remember(locale) { AppDateFormatter(locale) }
  LaunchedEffect(formatter) { viewModel.setDateFormatter(formatter) }
  val formatLabels =
    BlockFormat.entries.associate { format -> format to stringResource(format.labelRes()) }
  ProgressScreen(
    state = state.toUiState(formatLabels),
    onBack = onBack,
    onSelectExercise = viewModel::selectExercise,
    onRetryLoad = viewModel::retryLoad,
    modifier = modifier,
  )
}
