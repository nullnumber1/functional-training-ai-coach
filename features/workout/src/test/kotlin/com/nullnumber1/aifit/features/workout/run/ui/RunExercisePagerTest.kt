package com.nullnumber1.aifit.features.workout.run.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The hero exercise pages are controlled by the owner, exactly as the ViewModel drives them. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunExercisePagerTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `swiping changes the shown exercise and the position label`() {
    var state by mutableStateOf(sampleRunState().copy(itemIndex = 0))
    render(
      { state },
      onPageChanged = {
        state = state.copy(itemIndex = it)
        true
      },
    )
    compose.waitForIdle()
    compose.onNodeWithText(position(1)).assertIsDisplayed()
    compose.onNodeWithText("Back squat").assertIsDisplayed()

    compose.onNodeWithTag(RUN_EXERCISE_PAGER_TAG).performTouchInput { swipeLeft() }
    compose.waitForIdle()

    assertEquals(1, state.itemIndex)
    assertEquals(1, settledPage())
    compose.onNodeWithText(position(2)).assertIsDisplayed()
    compose.onNodeWithTag("${RUN_EXERCISE_PAGE_TAG}1").assertIsDisplayed()

    compose.onNodeWithTag(RUN_EXERCISE_PAGER_TAG).performTouchInput { swipeRight() }
    compose.waitForIdle()

    assertEquals(0, state.itemIndex)
    assertEquals(0, settledPage())
    compose.onNodeWithText(position(1)).assertIsDisplayed()
  }

  @Test
  fun `accessibility actions change the shown exercise`() {
    var state by mutableStateOf(sampleRunState().copy(itemIndex = 0))
    render(
      { state },
      onPageChanged = {
        state = state.copy(itemIndex = it)
        true
      },
    )
    compose.waitForIdle()
    compose.onNodeWithContentDescription(position(1)).assertIsDisplayed()

    runAction(label(R.string.run_next_exercise))
    compose.waitForIdle()
    assertEquals(1, state.itemIndex)
    assertEquals(1, settledPage())
    compose.onNodeWithText(position(2)).assertIsDisplayed()

    runAction(label(R.string.run_previous_exercise))
    compose.waitForIdle()
    assertEquals(0, state.itemIndex)
    assertEquals(0, settledPage())
    compose.onNodeWithText(position(1)).assertIsDisplayed()
  }

  /** A Sets page with no sets left is rejected: the pager returns to the item still in progress. */
  @Test
  fun `a rejected swipe returns the pager and the label to the current item`() {
    var state by mutableStateOf(sampleRunState().copy(itemIndex = 1, techniqueAvailable = true))
    render({ state }, onPageChanged = { false })
    compose.waitForIdle()
    assertEquals(1, settledPage())

    compose.onNodeWithTag(RUN_EXERCISE_PAGER_TAG).performTouchInput { swipeRight() }
    compose.waitForIdle()

    assertEquals(1, state.itemIndex)
    assertEquals(1, settledPage())
    compose.onNodeWithText(position(2)).assertIsDisplayed()
    compose.onNodeWithContentDescription("Technique for Romanian deadlift").assertIsDisplayed()
  }

  @Test
  fun `a rejected previous action leaves the current item shown`() {
    var state by mutableStateOf(sampleRunState().copy(itemIndex = 1, techniqueAvailable = true))
    render({ state }, onPageChanged = { false })
    compose.waitForIdle()

    runAction(label(R.string.run_previous_exercise))
    compose.waitForIdle()

    assertEquals(1, state.itemIndex)
    assertEquals(1, settledPage())
    compose.onNodeWithText(position(2)).assertIsDisplayed()
  }

  @Test
  fun `emom offers no manual paging but announces its interval position`() {
    val base = sampleAmrapState()
    var state by
      mutableStateOf(
        base.copy(block = base.block.copy(format = BlockFormat.Emom), itemIndex = 1),
      )
    render(
      { state },
      onPageChanged = {
        state = state.copy(itemIndex = it)
        true
      },
    )
    compose.waitForIdle()

    val actions =
      compose
        .onNodeWithTag(RUN_EXERCISE_PAGER_TAG)
        .fetchSemanticsNode()
        .config[SemanticsActions.CustomActions]
        .orEmpty()
    assertTrue(actions.isEmpty(), "EMOM must not offer manual paging")
    compose.onNodeWithText(position(2)).assertIsDisplayed()
  }

  private fun runAction(name: String): Boolean {
    val actions =
      checkNotNull(
        compose
          .onNodeWithTag(RUN_EXERCISE_PAGER_TAG)
          .fetchSemanticsNode()
          .config[SemanticsActions.CustomActions],
      )
    val action = actions.single { it.label == name }
    return action.action()
  }

  private fun render(state: () -> RunUiState, onPageChanged: (Int) -> Boolean) {
    compose.setContent {
      AppTheme {
        val current = state()
        WorkoutRunScreenContent(
          state = current,
          onStartPause = {},
          onNextBlock = {},
          onRoundTap = {},
          onFinish = {},
          onItemClick = {},
          onAdjust = {},
          onExerciseShown = onPageChanged,
        )
      }
    }
  }

  private fun settledPage(): Int =
    checkNotNull(
      compose
        .onNodeWithTag(RUN_EXERCISE_PAGER_TAG)
        .fetchSemanticsNode()
        .config[SettledExercisePage],
    )

  private fun label(resId: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId)
}

private fun position(index: Int): String =
  ApplicationProvider.getApplicationContext<Context>()
    .getString(R.string.run_exercise_position, index, 2)
