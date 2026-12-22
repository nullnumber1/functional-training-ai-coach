package com.nullnumber1.aifit.features.history.progress

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.technique.TechniqueContent
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.HistorySwitcherScreen
import com.nullnumber1.aifit.features.history.HistoryView
import com.nullnumber1.aifit.features.history.list.HistoryListUiState
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Technique entry points of the progress chip row and their restoration. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ProgressTechniqueTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `chip still filters and the info button opens technique`() {
    val selected = mutableListOf<String>()
    compose.setContent {
      AppTheme {
        HistorySwitcherScreen(
          view = HistoryView.Progress,
          onSelectView = {},
          listState = HistoryListUiState.Loading,
          progressState = sampleProgress,
          onOpen = {},
          onSelectExercise = { selected += it },
          onRetryLoad = {},
          techniqueOf = { _, name -> TechniqueContent(name, emptyList(), listOf("$name step")) },
        )
      }
    }

    compose.onNodeWithText("Bench press").performScrollTo().performClick()
    assertEquals(listOf("bench-press"), selected)

    compose
      .onNodeWithContentDescription("Technique for Back squat")
      .performScrollTo()
      .performClick()
    compose.waitForIdle()
    compose.onNodeWithText("Back squat step").assertExists()
    assertEquals(listOf("bench-press"), selected)
  }

  @Test
  fun `every metcon exercise name opens its own technique`() {
    val asked = mutableListOf<String>()
    compose.setContent {
      AppTheme {
        HistorySwitcherScreen(
          view = HistoryView.Progress,
          onSelectView = {},
          listState = HistoryListUiState.Loading,
          progressState = sampleProgress,
          onOpen = {},
          onSelectExercise = {},
          onRetryLoad = {},
          techniqueOf = { id, name ->
            asked += id
            TechniqueContent(name, emptyList(), listOf("$name step"))
          },
        )
      }
    }

    compose.onNodeWithText("Row").performScrollTo().performClick()
    compose.waitForIdle()
    compose.onNodeWithText("Row step").assertExists()
    assertEquals(listOf("row"), asked)
  }

  @Test
  fun `an open technique is resolved again after process death`() {
    var resolutions = 0
    val restoration = StateRestorationTester(compose)
    restoration.setContent {
      AppTheme {
        ProgressTechniqueHost(
          exerciseNames = mapOf("back-squat" to "Back squat"),
          techniqueOf = { _, name ->
            resolutions++
            TechniqueContent(name, emptyList(), listOf("restored step"))
          },
        ) { onTechnique ->
          Button(onClick = { onTechnique("back-squat") }) { Text("open") }
        }
      }
    }

    compose.onNodeWithText("open").performClick()
    compose.waitForIdle()
    compose.onNodeWithText("restored step").assertExists()
    assertEquals(1, resolutions)

    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()
    compose.onNodeWithText("restored step").assertExists()
    assertEquals(2, resolutions)
  }
}
