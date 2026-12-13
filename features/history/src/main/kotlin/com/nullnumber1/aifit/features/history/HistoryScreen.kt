package com.nullnumber1.aifit.features.history

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.history.list.HistoryListUiState
import com.nullnumber1.aifit.features.history.list.sampleHistoryRows
import com.nullnumber1.aifit.features.history.progress.sampleProgress

/**
 * Public entry point of the module: shows workout history with synthetic sample rows until a host
 * supplies the state (F13). The segment switch changes the view in place, without navigation.
 */
@Composable
fun HistoryScreen(modifier: Modifier = Modifier) {
  var view by rememberSaveable { mutableStateOf(HistoryView.Workouts) }
  HistorySwitcherScreen(
    view = view,
    onSelectView = { view = it },
    listState = HistoryListUiState.Content(sampleHistoryRows),
    progressState = sampleProgress,
    onOpen = {},
    onSelectExercise = {},
    onRetryLoad = {},
    modifier = modifier,
  )
}

@Preview(name = "History, light")
@Composable
private fun HistoryScreenLightPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Light)) { Surface { HistoryScreen() } }
}

@Preview(name = "History, dark")
@Composable
private fun HistoryScreenDarkPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Dark)) { Surface { HistoryScreen() } }
}
