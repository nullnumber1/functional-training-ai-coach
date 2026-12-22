package com.nullnumber1.aifit.features.history.vm

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nullnumber1.aifit.core.data.workout.PendingDebriefProcessorOwner
import com.nullnumber1.aifit.core.ui.technique.BlockSheetHost
import com.nullnumber1.aifit.core.ui.technique.BlockSheetTarget
import com.nullnumber1.aifit.core.ui.technique.TechniqueSheetHost
import com.nullnumber1.aifit.core.ui.technique.TechniqueSheetTarget
import com.nullnumber1.aifit.features.history.R
import com.nullnumber1.aifit.features.history.detail.HistoryDetailScreen

/**
 * Connected workout card. Unit words come from core:ui labels and the error explanation from the
 * module's string resources, keeping the mapper pure and the ViewModel free of Android resource
 * access. Back is owner-driven; deletion adds the same back navigation as a one-shot event.
 */
@Composable
fun HistoryDetailRoute(
  viewModel: HistoryDetailViewModel,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val debriefs =
    (LocalContext.current.applicationContext as? PendingDebriefProcessorOwner)
      ?.pendingDebriefProcessor
  val currentOnBack by rememberUpdatedState(onBack)
  var technique by remember { mutableStateOf<TechniqueSheetTarget?>(null) }
  var block by remember { mutableStateOf<BlockSheetTarget?>(null) }
  LaunchedEffect(viewModel) { viewModel.backEvents.collect { currentOnBack() } }
  HistoryDetailScreen(
    state = state.toUiState(errorText = stringResource(R.string.history_detail_error_body)),
    onBack = onBack,
    onProcessNow = { debriefs?.let { viewModel.processNow(it) } },
    onDeleteClick = viewModel::requestDelete,
    onDismissDelete = viewModel::dismissDelete,
    onConfirmDelete = viewModel::confirmDelete,
    onItemClick = { technique = it },
    onBlockClick = { block = it },
    modifier = modifier,
  )
  BlockSheetHost(target = block, onDismiss = { block = null })
  TechniqueSheetHost(target = technique, onDismiss = { technique = null })
}
