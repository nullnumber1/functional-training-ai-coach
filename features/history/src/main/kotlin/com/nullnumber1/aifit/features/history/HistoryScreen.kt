package com.nullnumber1.aifit.features.history

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.history.list.HistoryListScreen
import com.nullnumber1.aifit.features.history.list.HistoryListUiState
import com.nullnumber1.aifit.features.history.list.sampleHistoryRows

/**
 * Public entry point of the module: shows the history list with synthetic sample rows until a host
 * supplies the state (F13).
 */
@Composable
fun HistoryScreen(modifier: Modifier = Modifier) {
  HistoryListScreen(
    state = HistoryListUiState.Content(sampleHistoryRows),
    onOpen = {},
    onOpenProgress = {},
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
