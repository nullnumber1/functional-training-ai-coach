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
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nullnumber1.aifit.features.catalog.R
import com.nullnumber1.aifit.features.catalog.list.CatalogContent
import com.nullnumber1.aifit.features.catalog.list.CatalogFilter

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
  // Before the state is collected: the first list after process death is already filtered.
  rememberSaveable(viewModel, saver = filterSaver(viewModel)) { viewModel }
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

/**
 * Saves the filter that [viewModel] has at the moment of saving and gives it to a new ViewModel
 * after process death (#712). A ViewModel that already has a filter keeps it.
 */
private fun filterSaver(viewModel: CatalogViewModel): Saver<CatalogViewModel, Any> =
  Saver(
    save = { with(CatalogFilter.Saver) { save(it.currentFilter) } },
    restore = { saved ->
      CatalogFilter.Saver.restore(saved)?.let(viewModel::restoreFilter)
      viewModel
    },
  )
