package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/**
 * Hosts the Route's snackbar inside a modal sheet: the Activity window sits under the scrim, so a
 * host there would be dimmed and its Retry action unreachable (F11). A null state leaves previews
 * and standalone sheets unchanged.
 */
@Composable
internal fun SheetSnackbarHost(
  snackbarHostState: SnackbarHostState?,
  content: @Composable () -> Unit,
) {
  if (snackbarHostState == null) {
    content()
  } else {
    Box(Modifier.fillMaxWidth()) {
      content()
      SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier.align(Alignment.BottomCenter).imePadding(),
      )
    }
  }
}
