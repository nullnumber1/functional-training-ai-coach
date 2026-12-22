package com.nullnumber1.aifit.features.history.acceptance

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.HistoryView
import com.nullnumber1.aifit.features.history.R
import com.nullnumber1.aifit.features.history.vm.FakeCatalog
import com.nullnumber1.aifit.features.history.vm.FakeWorkouts
import com.nullnumber1.aifit.features.history.vm.HistoryListViewModel
import com.nullnumber1.aifit.features.history.vm.HistoryRoute
import com.nullnumber1.aifit.features.history.vm.ProgressViewModel
import com.nullnumber1.aifit.features.history.vm.progressClock
import com.nullnumber1.aifit.features.history.vm.progressZone
import com.nullnumber1.aifit.features.history.vm.weightedWorkout
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val FIRST_DAY = "2026-11-30T12:00:00Z"
private const val SECOND_DAY = "2026-12-05T12:00:00Z"

/**
 * Acceptance tests of #666 from stored workouts to the Progress screen: one weighted workout leaves
 * the Strength section empty and explained, a second one of the same lift charts it, and a delete
 * or a different lift brings the explanation back.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class StrengthHintJourneyAcceptanceTest {

  @get:Rule val compose = createComposeRule()

  private val catalog =
    FakeCatalog(
      listOf(
        Exercise(
          ExerciseId("squat"),
          "Back squat",
          MovementPattern.Squat,
          listOf(Equipment.Barbell),
        ),
        Exercise(
          ExerciseId("bench"),
          "Bench press",
          MovementPattern.PushHorizontal,
          listOf(Equipment.Barbell),
        ),
      ),
    )

  @Test
  fun `one weighted workout keeps the section empty and the hint names two workouts`() {
    open(listOf(weightedWorkout("w1", FIRST_DAY, "squat", 80.0)))

    assertStrengthIsEmpty()
    assertHintShown()
  }

  @Test
  fun `a second workout of the same lift shows it and removes the hint`() {
    val workouts = open(listOf(weightedWorkout("w1", FIRST_DAY, "squat", 80.0)))
    assertHintShown()

    compose.runOnIdle { workouts.publish(twoSquats()) }
    compose.waitForIdle()

    assertHintGone()
    compose.onNodeWithText("Back squat").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun `deleting one of two workouts empties the section and brings the hint back`() {
    val workouts = open(twoSquats())
    compose.onNodeWithText("Back squat").performScrollTo().assertIsDisplayed()
    assertHintGone()

    // The repository emits the list that remains after the delete; Progress only observes it.
    compose.runOnIdle { workouts.publish(listOf(weightedWorkout("w1", FIRST_DAY, "squat", 80.0))) }
    compose.waitForIdle()

    assertStrengthIsEmpty()
    assertHintShown()
  }

  @Test
  fun `two workouts with different lifts keep the hint`() {
    open(
      listOf(
        weightedWorkout("w1", FIRST_DAY, "squat", 80.0),
        weightedWorkout("w2", SECOND_DAY, "bench", 60.0),
      ),
    )

    assertStrengthIsEmpty()
    assertHintShown()
  }

  private fun twoSquats(): List<WorkoutRecord> =
    listOf(
      weightedWorkout("w1", FIRST_DAY, "squat", 80.0),
      weightedWorkout("w2", SECOND_DAY, "squat", 82.5),
    )

  private fun open(records: List<WorkoutRecord>): FakeWorkouts {
    val workouts = FakeWorkouts(records)
    val viewModel = ProgressViewModel(workouts, catalog, progressClock, progressZone)
    val list = HistoryListViewModel(workouts, progressZone, progressClock)
    compose.setContent {
      AppTheme {
        Surface {
          HistoryRoute(
            viewModel = list,
            progressViewModel = viewModel,
            view = HistoryView.Progress,
            onViewChange = {},
            onOpen = {},
          )
        }
      }
    }
    compose.waitForIdle()
    return workouts
  }

  private fun assertHintShown() {
    val hint = hint()
    assertStrengthHintNamesTwoWorkouts(hint)
    compose.onNodeWithText(hint).performScrollTo().assertIsDisplayed()
  }

  private fun assertHintGone() {
    compose.onNodeWithText(hint()).assertDoesNotExist()
  }

  private fun assertStrengthIsEmpty() {
    compose.onNodeWithText("Back squat").assertDoesNotExist()
    compose.onNodeWithText("Bench press").assertDoesNotExist()
  }

  private fun hint(): String =
    ApplicationProvider.getApplicationContext<Context>().getString(R.string.progress_strength_hint)
}
