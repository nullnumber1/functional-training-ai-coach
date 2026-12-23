package com.nullnumber1.aifit.features.checkin.today

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.ui.component.BlockSummary
import com.nullnumber1.aifit.core.ui.component.LoadingDotsTags
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.checkin.R
import com.nullnumber1.aifit.features.checkin.generation.GenerationErrorKind
import com.nullnumber1.aifit.features.checkin.generation.GenerationTags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

  @Test
  fun `the hero opens the workout`() {
    setContent(ready(next = nextWorkout))

    compose.onNodeWithTag(TodayActionTags.HERO).performClick()

    assertEquals(listOf("hero"), events)
  }

  @Test
  fun `the hero opens the workout while it is in progress`() {
    setContent(ready(next = nextWorkout.copy(inProgress = true)))

    compose.onNodeWithTag(TodayActionTags.HERO).performClick()

    assertEquals(listOf("hero"), events)
  }

  @Test
  fun `a block row opens its block`() {
    setContent(ready(next = nextWorkout))

    compose.onNodeWithTag(BlockRowTags.action(2)).performScrollTo().performClick()

    assertEquals(listOf("block:2"), events)
  }

  @Test
  fun `a block row opens its block while the workout is in progress`() {
    setContent(ready(next = nextWorkout.copy(inProgress = true)))

    compose.onNodeWithTag(BlockRowTags.action(2)).performScrollTo().performClick()

    assertEquals(listOf("block:2"), events)
  }

  @Test
  fun `the hero and every block row are button click targets with a spoken label`() {
    setContent(ready(next = nextWorkout))

    val hero = compose.onNodeWithTag(TodayActionTags.HERO).fetchSemanticsNode()
    assertEquals(Role.Button, hero.config[SemanticsProperties.Role])
    assertEquals(openWorkoutLabel, hero.config[SemanticsActions.OnClick].label)

    nextWorkout.blocks.indices.forEach { index ->
      val row =
        compose.onNodeWithTag(BlockRowTags.action(index)).performScrollTo().fetchSemanticsNode()
      assertEquals(Role.Button, row.config[SemanticsProperties.Role])
      assertEquals(openBlockLabel, row.config[SemanticsActions.OnClick].label)
    }
  }

  @Test
  fun `every block row is marked as a block summary for the layout guard`() {
    setContent(ready(next = nextWorkout))

    nextWorkout.blocks.indices.forEach { index ->
      val row = compose.onNodeWithTag(BlockRowTags.action(index)).fetchSemanticsNode()
      assertEquals(true, row.config.getOrNull(BlockSummary))
    }
  }

  @Test
  fun `an error without a workout offers its action and dismiss`() {
    val kind = mutableStateOf(GenerationErrorKind.Offline)
    compose.setContent {
      AppTheme {
        Surface {
          TodayScreen(
            state = ready(error = kind.value),
            onOpenNext = {},
            onCheckin = {},
            onGenerateWithoutCheckin = {},
            onOpenSettings = { events += "settings" },
            onRetry = { events += "retry" },
            onDismissError = { events += "dismiss" },
          )
        }
      }
    }
    val dismiss = context.getString(R.string.today_dismiss_error)

    compose.onNodeWithText(context.getString(R.string.today_retry)).performClick()
    compose.onNodeWithText(dismiss).performClick()
    compose.runOnIdle { kind.value = GenerationErrorKind.Unauthorized }
    compose.onNodeWithText(context.getString(R.string.today_settings)).performClick()
    compose.onNodeWithText(dismiss).performClick()

    assertEquals(listOf("retry", "dismiss", "settings", "dismiss"), events)
  }

  @Test
  fun `the hero and every block row keep a 48 dp touch target`() {
    setContent(ready(next = nextWorkout))

    (listOf(TodayActionTags.HERO) + nextWorkout.blocks.indices.map(BlockRowTags::action)).forEach {
      tag ->
      val node = compose.onNodeWithTag(tag).performScrollTo().fetchSemanticsNode()
      val bounds = node.touchBoundsInRoot
      val minimum = with(node.layoutInfo.density) { 48.dp.toPx() }
      assertTrue("$tag is ${bounds.width}px wide", bounds.width + 1f >= minimum)
      assertTrue("$tag is ${bounds.height}px tall", bounds.height + 1f >= minimum)
    }
  }

  private val context: Context = ApplicationProvider.getApplicationContext()
  private val openWorkoutLabel = context.getString(R.string.today_open_workout)
  private val openBlockLabel = context.getString(R.string.today_open_block)

  private val nextWorkout =
    NextWorkoutUi(
      "synthetic-workout",
      "Air Runner Intervals",
      45,
      listOf(
        BlockLine(BlockKind.Warmup, BlockFormat.Flow, 3),
        BlockLine(BlockKind.Strength, BlockFormat.Sets, 2),
        BlockLine(BlockKind.Metcon, BlockFormat.Intervals, 4),
      ),
      false,
    )

  private fun ready(
    next: NextWorkoutUi? = null,
    generating: Boolean = false,
    error: GenerationErrorKind? = null,
    late: Boolean = false,
    runPlaces: RunPlacesUi? = null,
    runAvailable: Boolean = next?.inProgress != true,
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
            onOpenWorkout = { events += "hero" },
            onOpenBlock = { index -> events += "block:$index" },
          )
        }
      }
    }
  }
}
