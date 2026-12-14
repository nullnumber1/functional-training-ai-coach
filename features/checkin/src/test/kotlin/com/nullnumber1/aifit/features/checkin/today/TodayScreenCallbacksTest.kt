package com.nullnumber1.aifit.features.checkin.today

import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.ui.component.LoadingDotsTags
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.checkin.generation.GenerationErrorKind
import com.nullnumber1.aifit.features.checkin.generation.GenerationTags
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class TodayScreenCallbacksTest {

  @get:Rule val compose = createComposeRule()

  private val events = mutableListOf<String>()

  @Test
  fun `generate without checkin calls its own callback`() {
    setContent(ready())

    compose.onNodeWithText("Generate without check-in").performClick()

    assertEquals(listOf("generate"), events)
  }

  @Test
  fun `checkin generate calls its own callback`() {
    setContent(ready())

    compose.onNodeWithText("Check in and generate").performClick()

    assertEquals(listOf("generate-checkin"), events)
  }

  @Test
  fun `start a run is a secondary action next to generation`() {
    setContent(ready())

    compose.onNodeWithText("Start a run").performClick()

    assertEquals(listOf("run"), events)
  }

  @Test
  @Config(qualifiers = "en-w411dp-h450dp-xxhdpi")
  fun `continue is reachable by scrolling in compact height and keeps its callback`() {
    setContent(ready(next = nextWorkout.copy(inProgress = true)))

    // With pinned actions the button sits on screen; in compact height it belongs to the scroll.
    compose.onNodeWithText("Continue").assertIsNotDisplayed()
    compose.onNodeWithText("Continue").performScrollTo().performClick()

    assertEquals(listOf("continue"), events)
  }

  @Test
  @Config(qualifiers = "en-w411dp-h480dp-xxhdpi")
  fun `continue stays pinned at the compact height boundary`() {
    setContent(ready(next = nextWorkout.copy(inProgress = true)))

    compose.onNodeWithText("Continue").assertIsDisplayed()
  }

  @Test
  fun `start a run is disabled while a workout is in progress`() {
    setContent(ready(runAvailable = false))

    compose.onNodeWithText("Start a run").assertIsNotEnabled()
  }

  @Test
  fun `no qualifying place opens the place settings from the run sheet`() {
    setContent(ready(runPlaces = RunPlacesUi(emptyList(), null, noPlace = true)))

    compose.onNodeWithText("Open settings").performClick()

    assertEquals(listOf("settings"), events)
  }

  @Test
  fun `a failed run places read offers a retry`() {
    setContent(ready(runPlaces = RunPlacesUi(emptyList(), null, failed = true)))

    compose.onNodeWithText("Retry").performClick()

    assertEquals(listOf("run-retry"), events)
  }

  @Test
  fun `retry in the error banner calls its own callback`() {
    setContent(ready(next = nextWorkout, error = GenerationErrorKind.Offline))

    compose.onNodeWithText("Retry").performClick()

    assertEquals(listOf("retry"), events)
  }

  @Test
  fun `settings calls its own callback`() {
    setContent(TodayUiState.NeedsSetup)

    compose.onNodeWithText("Open settings").performClick()

    assertEquals(listOf("settings"), events)
  }

  @Test
  fun `settings is reachable from an error banner with a ready workout`() {
    setContent(ready(next = nextWorkout, error = GenerationErrorKind.NotConfigured))

    compose.onNodeWithText("Settings").performClick()

    assertEquals(listOf("settings"), events)
  }

  @Test
  fun `cancel in progress calls its own callback`() {
    setContent(ready(generating = true))

    compose.onNodeWithTag(GenerationTags.CANCEL).performClick()

    assertEquals(listOf("cancel"), events)
  }

  @Test
  fun `error banner keeps the ready workout and can be dismissed`() {
    setContent(ready(next = nextWorkout, error = GenerationErrorKind.Offline))

    compose.onNodeWithText("Workout of the day").assertExists()
    compose.onNodeWithText("Start").assertExists()
    compose.onNodeWithText("Retry").assertExists()
    compose.onNodeWithText("Dismiss").performClick()

    assertEquals(listOf("dismiss"), events)
  }

  @Test
  fun `late progress swaps the caption and still offers cancel`() {
    setContent(ready(generating = true, late = true))

    compose.onNodeWithText("Picking exercises").assertExists()
    compose.onNodeWithText("Building your workout").assertDoesNotExist()
    compose.onNodeWithTag(LoadingDotsTags.ROOT).assertExists()
    compose.onNodeWithTag(GenerationTags.CANCEL).assertExists()
  }

  private val nextWorkout =
    NextWorkoutUi(
      "synthetic-workout",
      "Air Runner Intervals",
      45,
      listOf(
        BlockLine(BlockKind.Warmup, BlockFormat.Flow, 3),
        BlockLine(BlockKind.Strength, BlockFormat.Sets, 2),
      ),
      false,
    )

  private fun ready(
    next: NextWorkoutUi? = null,
    generating: Boolean = false,
    error: GenerationErrorKind? = null,
    late: Boolean = false,
    runPlaces: RunPlacesUi? = null,
    runAvailable: Boolean = true,
  ) =
    TodayUiState.Ready(
      next,
      5,
      generating,
      error,
      DayPart.Evening,
      late,
      runPlaces = runPlaces,
      runAvailable = runAvailable,
    )

  private fun setContent(state: TodayUiState) {
    compose.setContent {
      AppTheme {
        Surface {
          TodayScreen(
            state = state,
            onOpenNext = { events += "continue" },
            onCheckin = { events += "generate-checkin" },
            onGenerateWithoutCheckin = { events += "generate" },
            onOpenSettings = { events += "settings" },
            onRetry = { events += "retry" },
            onCancel = { events += "cancel" },
            onDismissError = { events += "dismiss" },
            onStartRun = { events += "run" },
            onRetryRunPlaces = { events += "run-retry" },
            onOpenRunSettings = { events += "settings" },
          )
        }
      }
    }
  }
}
