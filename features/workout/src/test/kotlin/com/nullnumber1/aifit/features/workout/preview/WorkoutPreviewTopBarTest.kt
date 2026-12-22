package com.nullnumber1.aifit.features.workout.preview

import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.model.BlockUi
import com.nullnumber1.aifit.features.workout.model.ItemUi
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The preview header keeps `exitUntilCollapsed` after the switch to a two-rows app bar. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WorkoutPreviewTopBarTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `scrolling collapses the header to the small title`() {
    compose.setContent {
      AppTheme {
        Surface {
          WorkoutPreviewScreen(
            content,
            {},
            {},
            { _, _ -> },
            {},
            {},
            { _, _ -> },
            rememberTextFieldState(),
            {},
            {},
            workoutId = ID,
          )
        }
      }
    }
    compose.waitForIdle()
    compose.onNodeWithTag(PREVIEW_TITLE_EXPANDED).assertIsDisplayed()

    compose.onNodeWithText("Position 20").performScrollTo()
    compose.waitForIdle()

    compose.onNodeWithTag(PREVIEW_TITLE_COLLAPSED).assertIsDisplayed()
    compose.onAllNodesWithTag(PREVIEW_TITLE_EXPANDED).assertCountEquals(0)
  }

  private companion object {
    const val ID = "synthetic-workout"

    val content =
      PreviewUiState.Content(
        title = "Full body strength",
        rationale = "A short plan for the test.",
        estimatedMinutes = 45,
        blocks =
          (0..20).map { index ->
            BlockUi(
              index,
              BlockKind.Strength,
              BlockFormat.Sets,
              TimerSpec(null, null, null, null, null, null),
              listOf(
                ItemUi(
                  0,
                  "Position $index",
                  Item("synthetic", null, 3, 8, null, null, null, null, null, null),
                  false,
                ),
              ),
              null,
              false,
              false,
            )
          },
        feedback = "",
        reworking = false,
        reworkError = null,
      )
  }
}
