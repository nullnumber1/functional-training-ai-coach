package com.nullnumber1.aifit.acceptance

import android.app.Application
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedDispatcher
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.AifitApp
import com.nullnumber1.aifit.AppNavHost
import com.nullnumber1.aifit.R
import com.nullnumber1.aifit.WidgetLaunch
import com.nullnumber1.aifit.WidgetLaunchEvent
import com.nullnumber1.aifit.WidgetUpdater
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R as WorkoutR
import com.nullnumber1.aifit.navigation.Destination
import kotlin.test.assertFalse
import kotlin.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val DRAFT_BACK_WAIT_MS = 10_000L

/**
 * Acceptance tests of #689 in the real navigation of the app: the note typed on the summary is
 * there again after the system back, whichever way it comes. The workout has all blocks done, so
 * the run screen offers only Finish workout.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SummaryDraftBackAcceptanceTest {
  @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

  private val app = ApplicationProvider.getApplicationContext<Application>() as AifitApp
  private var launch by mutableStateOf<WidgetLaunchEvent?>(null)
  private var launches = 0L
  private var workoutId = ""

  @Before
  fun setUp() {
    app.widgetUpdaterOverride = WidgetUpdater {}
    workoutId = runBlocking {
      val at = Instant.fromEpochMilliseconds(1_796_000_000_000L)
      val id = app.graph.workouts.createGenerated(draftPlan, null, 1, at)
      app.graph.workouts.start(id)
      draftPlan.blocks.indices.forEach { app.graph.workouts.markBlockCompleted(id, it) }
      id
    }
    compose.setContent {
      AppTheme { AppNavHost(start = Destination.Home, widgetLaunch = launch) }
    }
  }

  @Test
  fun `the note is there again after the back button`() {
    openSummary()
    typeNote()

    back { onBackPressed() }

    assertLeft()
    openSummary()
    assertNote()
  }

  @Test
  fun `the note is there again after the back gesture`() {
    openSummary()
    typeNote()

    back {
      dispatchOnBackStarted(backEvent(0f))
      dispatchOnBackProgressed(backEvent(0.5f))
      onBackPressed()
    }

    assertLeft()
    openSummary()
    assertNote()
  }

  @Test
  fun `two quick back presses keep the note and leave Today on the screen`() {
    openSummary()
    typeNote()

    back {
      onBackPressed()
      onBackPressed()
    }

    assertLeft()
    assertFalse(compose.activity.isFinishing, "the app is closed")
    openSummary()
    assertNote()
  }

  /** The widget opens the run of the workout in progress; Finish leads to its summary. */
  private fun openSummary() {
    compose.runOnIdle {
      launches++
      launch = WidgetLaunchEvent(launches, WidgetLaunch.OpenWorkout(workoutId))
    }
    val finish = app.getString(WorkoutR.string.run_finish_workout)
    compose.waitUntil(DRAFT_BACK_WAIT_MS) {
      compose.onAllNodesWithText(finish).fetchSemanticsNodes().size == 1
    }
    compose.onNodeWithText(finish).performClick()
    compose.waitUntil(DRAFT_BACK_WAIT_MS) { noteFields() == 1 }
    compose.waitForIdle()
  }

  private fun typeNote() {
    compose.onNode(hasSetTextAction()).performScrollTo().performTextReplacement(DRAFT_NOTE)
    compose.waitForIdle()
  }

  private fun assertNote() {
    compose.onNode(hasSetTextAction()).assertTextContains(DRAFT_NOTE)
  }

  private fun assertLeft() {
    compose.waitUntil(DRAFT_BACK_WAIT_MS) { noteFields() == 0 }
    compose.waitForIdle()
    compose.onAllNodesWithText(app.getString(R.string.tab_today)).assertCountEquals(1)
  }

  private fun noteFields(): Int = compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size

  private fun back(action: OnBackPressedDispatcher.() -> Unit) {
    compose.runOnUiThread { compose.activity.onBackPressedDispatcher.action() }
    compose.waitForIdle()
  }

  private fun backEvent(progress: Float): BackEventCompat =
    BackEventCompat(
      touchX = 0f,
      touchY = 0f,
      progress = progress,
      swipeEdge = BackEventCompat.EDGE_LEFT,
    )
}
