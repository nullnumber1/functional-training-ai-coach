package com.nullnumber1.aifit

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.ui.motion.LocalSharedTransitionScope
import com.nullnumber1.aifit.core.ui.motion.SharedTitleSemantics
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import com.nullnumber1.aifit.features.checkin.R as CheckinR
import com.nullnumber1.aifit.features.checkin.today.DayPart
import com.nullnumber1.aifit.features.checkin.today.NextWorkoutUi
import com.nullnumber1.aifit.features.checkin.today.TodayScreen
import com.nullnumber1.aifit.features.checkin.today.TodayUiState
import com.nullnumber1.aifit.features.workout.R as WorkoutR
import com.nullnumber1.aifit.features.workout.model.BlockUi
import com.nullnumber1.aifit.features.workout.preview.PreviewUiState
import com.nullnumber1.aifit.features.workout.preview.WorkoutPreviewScreen
import com.nullnumber1.aifit.features.workout.run.ui.RunScreenState
import com.nullnumber1.aifit.features.workout.run.ui.RunUiState
import com.nullnumber1.aifit.features.workout.run.ui.WorkoutRunScreen
import com.nullnumber1.aifit.navigation.Destination
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The workout title is one shared element across Today, preview and run. Every pair must settle
 * without bypassing implicit wait: two elements with the same key keep producing frames forever.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WorkoutTitleTransitionTest {

  @get:Rule val compose = createComposeRule()

  private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
  private val previousScale = animatorDurationScale(resolver)

  @After
  fun restoreSystemScale() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, previousScale)
  }

  @Test
  fun `Today starts the workout and the title flies to the preview`() {
    start(Destination.Home)
    click(label(CheckinR.string.today_start))
    assertSharedTransition()
  }

  @Test
  fun `the preview starts the workout and the title flies to the run`() {
    start(Destination.WorkoutPreview(ID))
    click(label(WorkoutR.string.preview_start_workout))
    assertSharedTransition()
  }

  @Test
  fun `Today continues a started workout and the title flies straight to the run`() {
    start(Destination.Home, inProgress = true)
    click(label(CheckinR.string.today_continue))
    assertSharedTransition()
  }

  private fun start(where: Destination, inProgress: Boolean = false) {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    compose.mainClock.autoAdvance = false
    compose.setContent {
      AppTheme {
        SharedTransitionLayout {
          CompositionLocalProvider(LocalSharedTransitionScope provides this) {
            val backStack = rememberNavBackStack(where)
            TitleNavDisplay(
              backStack = backStack,
              inProgress = inProgress,
              onOpen = { backStack.add(it) },
              onReplaceTop = { replaceTop(backStack, it) },
              onBack = { backStack.removeLastOrNull() },
            )
          }
        }
      }
    }
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()
    val initial = compose.onAllNodes(sharedTitle()).fetchSemanticsNodes()
    assertEquals("source title is not shared: found ${initial.size} nodes", 1, initial.size)
  }

  @Composable
  private fun TitleNavDisplay(
    backStack: List<NavKey>,
    inProgress: Boolean,
    onOpen: (Destination) -> Unit,
    onReplaceTop: (Destination) -> Unit,
    onBack: () -> Unit,
  ) {
    NavDisplay(
      backStack = backStack,
      onBack = onBack,
      entryProvider =
        entryProvider<NavKey> {
          entry<Destination.Home> {
            TodayScreen(
              state =
                TodayUiState.Ready(
                  NextWorkoutUi(ID, TITLE, 45, emptyList(), inProgress),
                  3,
                  false,
                  null,
                  DayPart.Evening,
                ),
              onOpenNext = {
                onOpen(
                  if (inProgress) Destination.WorkoutRun(ID) else Destination.WorkoutPreview(ID),
                )
              },
              onCheckin = {},
              onGenerateWithoutCheckin = {},
              onOpenSettings = {},
              onRetry = {},
            )
          }
          entry<Destination.WorkoutPreview> { key ->
            WorkoutPreviewScreen(
              state =
                PreviewUiState.Content(
                  title = TITLE,
                  rationale = "A short plan for the test.",
                  estimatedMinutes = 45,
                  blocks = emptyList(),
                  feedback = "",
                  reworking = false,
                  reworkError = null,
                ),
              onBack = onBack,
              onStart = { onReplaceTop(Destination.WorkoutRun(key.workoutId)) },
              onItemClick = { _, _ -> },
              onTimerClick = {},
              onAddItem = {},
              onConfirmSuggestion = { _, _ -> },
              feedbackField = rememberTextFieldState(),
              onRework = {},
              onDismissConfirmError = {},
              workoutId = key.workoutId,
            )
          }
          entry<Destination.WorkoutRun> { key ->
            WorkoutRunScreen(
              state = RunScreenState.Ready(runState),
              onStartPause = {},
              onNextBlock = {},
              onRoundTap = {},
              onFinish = {},
              onItemClick = {},
              onAdjust = {},
              onBack = onBack,
              workoutId = key.workoutId,
            )
          }
        },
    )
  }

  private fun click(text: String) {
    compose.onAllNodes(hasText(text))[0].performClick()
  }

  /** Inspect one frame into the transition, then require the nav to reach idle on its own. */
  private fun assertSharedTransition() {
    compose.mainClock.advanceTimeByFrame()
    val during = compose.runWithoutImplicitWait {
      compose.onAllNodes(sharedTitle()).fetchSemanticsNodes()
    }
    assertEquals("title is not shared: found ${during.size} nodes", 1, during.size)

    compose.mainClock.advanceTimeBy(SETTLE_MS)
    compose.mainClock.autoAdvance = true
    compose.waitForIdle()

    compose.onAllNodes(sharedTitle()).assertCountEquals(1)
    compose.onAllNodes(sharedTitle())[0].assertIsDisplayed()
  }

  private fun sharedTitle() =
    hasText(TITLE) and SemanticsMatcher.expectValue(SharedTitleSemantics.Active, true)

  private fun label(id: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id)

  private companion object {
    const val ID = "synthetic-workout"
    const val TITLE = "Full body strength"
    const val SETTLE_MS = 5000L
    val runState =
      RunUiState(
        title = TITLE,
        blockIndex = 0,
        blockCount = 1,
        block =
          BlockUi(
            0,
            BlockKind.Strength,
            BlockFormat.Sets,
            TimerSpec(null, null, null, null, null, null),
            emptyList(),
            null,
            false,
            false,
          ),
        timer = null,
        remainingMinutes = null,
        timerAvailable = false,
        roundsCounted = 0,
        canCountRounds = false,
        canFinishEarly = false,
        isLastBlock = true,
      )
  }
}
