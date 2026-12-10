package com.nullnumber1.aifit.features.history.vm

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nullnumber1.aifit.features.history.list.HistoryListScreen

/**
 * Connected history list: all navigation is owner-driven, so the two callbacks are forwarded
 * directly and there is no one-shot navigation event to consume here.
 */
@Composable
fun HistoryListRoute(
  viewModel: HistoryListViewModel,
  onOpen: (String) -> Unit,
  onOpenProgress: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  HistoryListScreen(
    state = state,
    onOpen = onOpen,
    onOpenProgress = onOpenProgress,
    modifier = modifier,
  )
}
