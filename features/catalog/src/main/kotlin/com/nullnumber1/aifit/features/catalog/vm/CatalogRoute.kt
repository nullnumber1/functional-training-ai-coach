package com.nullnumber1.aifit.features.catalog.vm

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nullnumber1.aifit.features.catalog.R
import com.nullnumber1.aifit.features.catalog.list.CatalogContent

/**
 * Connected catalog screen (F12/F5). Navigation and the confirmation error are one-shot signals;
 * every filter event goes back to the ViewModel, leaving [CatalogContent] stateless.
 */
@Composable
fun CatalogRoute(
  viewModel: CatalogViewModel,
  onOpen: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val currentOnOpen by rememberUpdatedState(onOpen)
  val snackbarHost = remember { SnackbarHostState() }
  val confirmFailed = stringResource(R.string.catalog_confirm_failed)

  LaunchedEffect(viewModel) {
    viewModel.events.collect { event ->
      when (event) {
        is CatalogEvent.Open -> currentOnOpen(event.exerciseId)
        CatalogEvent.ConfirmFailed -> snackbarHost.showSnackbar(confirmFailed)
      }
    }
  }

  Box(modifier.fillMaxSize()) {
    CatalogContent(
      state = state,
      onQuery = viewModel::onQuery,
      onTogglePattern = viewModel::onTogglePattern,
      onToggleEquipment = viewModel::onToggleEquipment,
      onClearFilters = viewModel::clearFilters,
      onOpen = viewModel::openExercise,
      onConfirm = viewModel::confirm,
      onRetry = viewModel::retry,
    )
    SnackbarHost(snackbarHost, Modifier.align(Alignment.BottomCenter))
  }
}
