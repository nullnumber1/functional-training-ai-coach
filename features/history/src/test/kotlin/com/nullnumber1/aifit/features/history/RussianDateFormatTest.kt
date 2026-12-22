package com.nullnumber1.aifit.features.history

import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.detail.HistoryDetailScreen
import com.nullnumber1.aifit.features.history.detail.sampleDetailContent
import com.nullnumber1.aifit.features.history.list.HistoryListUiState
import com.nullnumber1.aifit.features.history.list.sampleHistoryRows
import com.nullnumber1.aifit.features.history.progress.ProgressUiState
import java.util.Locale
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Dates in both history screens follow the UI locale, not the process default. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class RussianDateFormatTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `history list dates and month header follow the configuration locale`() {
    val previous = Locale.getDefault()
    Locale.setDefault(Locale.US)
    try {
      compose.setContent {
        AppTheme {
          Surface {
            HistorySwitcherScreen(
              view = HistoryView.Workouts,
              onSelectView = {},
              listState = HistoryListUiState.Content(sampleHistoryRows),
              progressState = ProgressUiState.Loading,
              onOpen = {},
              onSelectExercise = {},
              onRetryLoad = {},
            )
          }
        }
      }
      compose.onNodeWithText("30 нояб.", useUnmergedTree = true).assertExists()
      compose.onNodeWithText("Декабрь 2026").assertExists()
      compose.onNodeWithText("Nov 30", useUnmergedTree = true).assertDoesNotExist()
      compose.onNodeWithText("December 2026").assertDoesNotExist()
    } finally {
      Locale.setDefault(previous)
    }
  }

  @Test
  fun `history detail dates follow the configuration locale`() {
    val previous = Locale.getDefault()
    Locale.setDefault(Locale.US)
    try {
      compose.setContent { AppTheme { Surface { HistoryDetailScreen(sampleDetailContent, {}) } } }
      compose.onNodeWithText("28 дек. 2026 г.", substring = true).assertExists()
      compose.onAllNodesWithText("28 дек.").assertCountEquals(2)
      compose.onAllNodesWithText("09:12").assertCountEquals(1)
      compose.onNodeWithText("Dec 28", substring = true).assertDoesNotExist()
    } finally {
      Locale.setDefault(previous)
    }
  }
}
