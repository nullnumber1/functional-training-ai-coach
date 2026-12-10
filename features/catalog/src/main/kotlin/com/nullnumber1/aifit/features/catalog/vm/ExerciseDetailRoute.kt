package com.nullnumber1.aifit.features.catalog.vm

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nullnumber1.aifit.features.catalog.detail.ExerciseDetailScreen

/** Connected exercise card (F12/F13); leaving the screen is owner-driven. */
@Composable
fun ExerciseDetailRoute(
  viewModel: ExerciseDetailViewModel,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  ExerciseDetailScreen(
    state = state,
    onBack = onBack,
    onRetry = viewModel::retry,
    modifier = modifier,
  )
}
