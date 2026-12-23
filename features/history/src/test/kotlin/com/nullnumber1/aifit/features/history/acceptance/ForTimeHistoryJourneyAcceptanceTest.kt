package com.nullnumber1.aifit.features.history.acceptance

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.R
import com.nullnumber1.aifit.features.history.vm.FakeCatalog
import com.nullnumber1.aifit.features.history.vm.FakeWorkouts
import com.nullnumber1.aifit.features.history.vm.HistoryDetailRoute
import com.nullnumber1.aifit.features.history.vm.HistoryDetailViewModel
import com.nullnumber1.aifit.features.history.vm.completedWorkout
import com.nullnumber1.aifit.features.history.vm.historyZone
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Acceptance tests of #710 from a stored workout to the detail screen: the For Time result of a
 * finished run keeps its measured time when the record is read back, including after the process is
 * recreated with a pending debrief.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ForTimeHistoryJourneyAcceptanceTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `a stored for time result is shown with its time in the workout detail`() {
    val record = record()
    val workouts = FakeWorkouts(listOf(record))
    val viewModel = HistoryDetailViewModel(record.id, workouts, FakeCatalog(), historyZone)

    compose.setContent { AppTheme { Surface { HistoryDetailRoute(viewModel, {}) } } }
    compose.waitForIdle()

    assertChip("14 s")
    assertChip("0 rounds", count = 0)
  }

  /**
   * Break scenario 2: the process dies after the block finished and before the debrief. Only the
   * stored record remains, and a fresh view model and composition read the time back.
   */
  @Test
  fun `a workout restored after process death shows the time of a pending debrief`() {
    val record = record(debriefPending = true)
    val workouts = FakeWorkouts(listOf(record))
    val before = HistoryDetailViewModel(record.id, workouts, FakeCatalog(), historyZone)
    val after = HistoryDetailViewModel(record.id, workouts, FakeCatalog(), historyZone)
    var current by mutableStateOf(before)

    compose.setContent {
      AppTheme {
        Surface {
          key(current) { HistoryDetailRoute(current, {}) }
        }
      }
    }
    compose.waitForIdle()
    text(label(R.string.history_debrief_pending))
    assertChip("14 s")

    // The in-memory view model is gone; the same stored record is read by a new one.
    compose.runOnIdle { current = after }
    compose.waitForIdle()

    text(label(R.string.history_debrief_pending))
    assertChip("14 s")
    assertChip("0 rounds", count = 0)
  }

  /** One finished For Time block stores 14 s and zero counted rounds. */
  private fun record(debriefPending: Boolean = false) =
    completedWorkout.copy(
      metconResults =
        listOf(MetconResult(1, rounds = 0, extraReps = null, timeSec = 14, cappedOut = false)),
      debriefPending = debriefPending,
    )

  private fun text(value: String, count: Int = 1) {
    compose.onAllNodesWithText(value).assertCountEquals(count)
  }

  private fun chip(value: String): Int =
    compose.onAllNodesWithContentDescription(value).fetchSemanticsNodes().maxOfOrNull { node ->
      node.config[SemanticsProperties.ContentDescription].count { it == value }
    } ?: 0

  private fun assertChip(value: String, count: Int = 1) {
    assertEquals(count, chip(value), "chip \"$value\"")
  }

  private fun label(resId: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId)
}
