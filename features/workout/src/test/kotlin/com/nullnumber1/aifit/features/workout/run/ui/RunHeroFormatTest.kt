package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The hero names an exercise only where the run knows which one is being done: Sets by its next
 * sets, EMOM by its interval, and any format when the block has a single item. Multi-item AMRAP,
 * For Time, Flow, Intervals and Tabata have no defined current exercise, so they show no card.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunHeroFormatTest {
  @get:Rule val compose = createComposeRule()

  @Test fun `sets keeps the exercise card`() = assertHero(BlockFormat.Sets, showsExercise = true)

  @Test fun `emom keeps the exercise card`() = assertHero(BlockFormat.Emom, showsExercise = true)

  @Test fun `amrap hides the exercise card`() = assertHero(BlockFormat.Amrap, showsExercise = false)

  @Test
  fun `for time hides the exercise card`() = assertHero(BlockFormat.ForTime, showsExercise = false)

  @Test fun `flow hides the exercise card`() = assertHero(BlockFormat.Flow, showsExercise = false)

  @Test
  fun `intervals hides the exercise card`() =
    assertHero(BlockFormat.Intervals, showsExercise = false)

  @Test
  fun `tabata hides the exercise card`() = assertHero(BlockFormat.Tabata, showsExercise = false)

  @Test
  fun `a single-item amrap keeps the exercise card`() =
    assertHero(BlockFormat.Amrap, showsExercise = true, itemCount = 1)

  @Test
  fun `a single-item flow keeps the exercise card`() =
    assertHero(BlockFormat.Flow, showsExercise = true, itemCount = 1)

  private fun assertHero(
    format: BlockFormat,
    showsExercise: Boolean,
    itemCount: Int = 2,
  ) {
    val base = sampleAmrapState()
    val state =
      base.copy(
        block =
          base.block.copy(
            format = format,
            items = base.block.items.take(itemCount.coerceAtMost(base.block.items.size)),
          ),
      )
    compose.setContent {
      AppTheme { WorkoutRunScreenContent(state, {}, {}, {}, {}, {}, {}) }
    }
    compose.waitForIdle()

    compose.onNodeWithTag(RUN_TIMER_RING_TAG).assertIsDisplayed()
    if (showsExercise) {
      compose.onNodeWithTag(RUN_EXERCISE_PAGER_TAG).assertIsDisplayed()
    } else {
      compose.onAllNodesWithTag(RUN_EXERCISE_PAGER_TAG).assertCountEquals(0)
    }
    // The hero shows no counted rounds in any format: the sample counts five rounds, whose English
    // label is "rounds done".
    compose.onAllNodesWithText("rounds done", substring = true).assertCountEquals(0)
  }
}
