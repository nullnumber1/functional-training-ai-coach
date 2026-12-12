package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.nullnumber1.aifit.core.ui.theme.AppTheme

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
    // The host is a sibling below the sheet body: a snackbar takes its own height and lifts the
    // bottom action instead of covering it. The body keeps its wrap-content size.
    Column(Modifier.fillMaxWidth()) {
      Box(
        Modifier.fillMaxWidth()
          .then(
            if (snackbarHostState.currentSnackbarData != null) {
              Modifier.consumeWindowInsets(WindowInsets.ime)
            } else {
              Modifier
            },
          ),
      ) {
        content()
      }
      SnackbarHost(
        hostState = snackbarHostState,
        modifier =
          Modifier.fillMaxWidth()
            .then(
              if (snackbarHostState.currentSnackbarData != null) {
                Modifier.imePadding().padding(top = AppTheme.spacing.xs)
              } else {
                Modifier
              },
            ),
      )
    }
  }
}
