package com.nullnumber1.aifit.features.history.detail

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.history.BodyArea
import com.nullnumber1.aifit.core.model.history.EditSource
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.PlaceLabel
import com.nullnumber1.aifit.features.history.R
import com.nullnumber1.aifit.features.history.vm.FakeCatalog
import com.nullnumber1.aifit.features.history.vm.FakeWorkouts
import com.nullnumber1.aifit.features.history.vm.HistoryDetailRoute
import com.nullnumber1.aifit.features.history.vm.HistoryDetailViewModel
import com.nullnumber1.aifit.features.history.vm.completedWorkout
import com.nullnumber1.aifit.features.history.vm.historyZone
import java.time.LocalDateTime
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class HistoryDetailScreenTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `plan fact edits and feedback are rendered as supplied`() {
    setContent(sampleDetailContent)

    text("Morning strength")
    text("Push and pull in balance, with a short interval finisher before stretching.")
    text(label(R.string.history_status_completed))
    // Each logged set is its own chip row; the metcon result is split into chips by core:ui.
    text("Done")
    assertEquals(2, chipDescriptions("60 kg"))
    assertEquals(1, chipDescriptions("57.5 kg"))
    assertEquals(1, chipDescriptions("4 reps"))
    // Only the push-up: the burpee belongs to a metcon whose result is on the block.
    text("Not logged", 1)
    assertEquals(1, chipDescriptions("8 rounds"))
    assertEquals(1, chipDescriptions("96 reps"))
    text("Manual")
    // Source label and coach feedback are separate accessibility nodes, without text punctuation.
    text("Coach")
    text("Shoulder hurts")
    text("Coach:", 0, substring = true)
    text("\u201C", 0, substring = true)
    text("\u201D", 0, substring = true)
    text("Bench press")
    text("Overhead press")
    compose
      .onAllNodesWithContentDescription(label(R.string.history_detail_effort_description, 7, 10))
      .assertCountEquals(1)
  }

  @Test
  fun `a run fact shows distance time and computed pace as chips`() {
    setContent(runDetailContent())

    assertEquals(1, chipDescriptions("1 km"))
    assertEquals(1, chipDescriptions("5 min 30 s"))
    assertEquals(1, chipDescriptions("5 min 30 s per km"))
  }

  @Test
  fun `strength facts show no run pace`() {
    setContent(sampleDetailContent)

    compose.onAllNodesWithContentDescription("per km", substring = true).assertCountEquals(0)
  }

  @Test
  fun `a run session uses a localized title and hides an empty coach note`() {
    setContent(sampleDetailContent.copy(title = "Run", rationale = "", isRunSession = true))

    text("Run")
    text(label(R.string.history_detail_why), 0)
  }

  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  @Test
  fun `a run session title is localized in Russian`() {
    setContent(sampleDetailContent.copy(title = "Run", rationale = "", isRunSession = true))

    text("Бег")
    text(label(R.string.history_detail_why), 0)
  }

  @Test
  fun `card shows the place of the workout`() {
    setContent(sampleDetailContent.copy(place = PlaceLabel.Named("Outdoors")))

    text("Outdoors")
    compose
      .onAllNodesWithContentDescription(label(R.string.history_place), useUnmergedTree = true)
      .assertCountEquals(1)
    text("${label(R.string.history_place)}: Outdoors", 0)
  }

  @Test
  fun `card without a place hides the place row`() {
    setContent(sampleDetailContent.copy(place = null))

    compose
      .onAllNodesWithContentDescription(label(R.string.history_place), useUnmergedTree = true)
      .assertCountEquals(0)
    text("Gym", 0)
    text("Outdoors", 0)
  }

  @Test
  fun `capped metcon and multiple sore areas are structural with no glued text`() {
    val metcon = sampleDetailContent.blocks.last()
    setContent(
      sampleDetailContent.copy(
        checkin = CheckinUi(60, 3, listOf(BodyArea.Shoulders, BodyArea.Knees), "Rack was busy"),
        blocks =
          listOf(
            metcon.copy(metconResult = MetconResult(0, 5, 12, null, cappedOut = true)),
          ),
      ),
    )

    assertEquals(1, chipDescriptions("5 rounds"))
    assertEquals(1, chipDescriptions("12 reps"))
    text("Capped")
    text("Shoulders")
    text("Knees")
    compose.onNodeWithText("\u00B7", substring = true).assertDoesNotExist()
    compose.onNodeWithText(" + ", substring = true).assertDoesNotExist()
  }

  @Test
  fun `cancelled workout has no facts edits or feedback`() {
    setContent(cancelledDetailContent())

    text(label(R.string.history_status_cancelled))
    text("Done", 0)
    text("Coach:", 0, substring = true)
    text("\u201C", 0, substring = true)
    text(label(R.string.history_detail_not_logged), 3)
  }

  @Test
  fun `header counts strength sets only and shows duration and tonnage`() {
    setContent(sampleDetailContent)

    compose.onAllNodesWithContentDescription("54 min").assertCountEquals(1)
    // The header tile and the edits island's "was" dose chip both read "3 sets"; a row's merged
    // semantics mention its plan chip too, but not as a standalone description.
    assertEquals(
      2,
      compose.onAllNodesWithContentDescription("3 sets").fetchSemanticsNodes().count {
        it.config[SemanticsProperties.ContentDescription] == listOf("3 sets")
      },
    )
    compose.onAllNodesWithContentDescription("4 sets").assertCountEquals(0)
    compose.onAllNodesWithContentDescription("830 kg").assertCountEquals(1)
  }

  @Test
  fun `null header tiles are hidden`() {
    setContent(cancelledDetailContent())

    compose.onAllNodesWithContentDescription("min", substring = true).assertCountEquals(0)
    compose.onAllNodesWithContentDescription("kg", substring = true).assertCountEquals(0)
  }

  @Test
  fun `edits use structural names chips and icons instead of arrow strings`() {
    setContent(sampleDetailContent)

    // One plan row, the swap's new name and the dose title; only the last two belong to edits.
    text("Push-up", 3)
    assertEquals(1, chipDescriptions("3 sets"))
    assertEquals(1, chipDescriptions("2 sets"))
    compose
      .onAllNodesWithContentDescription(label(R.string.history_detail_edit_replaced_with))
      .assertCountEquals(1)
    compose
      .onAllNodesWithContentDescription(label(R.string.history_detail_edit_changed_to))
      .assertCountEquals(1)
    compose
      .onAllNodesWithContentDescription(label(R.string.history_detail_edit_exercise_removed))
      .assertCountEquals(1)
    compose.onAllNodesWithText("→", substring = true).assertCountEquals(0)
    compose.onAllNodesWithText("->", substring = true).assertCountEquals(0)
  }

  @Test
  fun `coach edit without feedback text has no empty quotes`() {
    setContent(
      sampleDetailContent.copy(
        edits =
          listOf(
            EditUi(
              LocalDateTime.of(2026, 12, 28, 9, 20),
              EditSource.AiFeedback,
              null,
              listOf(EditChangeUi.ItemRemoved("Overhead press")),
            ),
          ),
      ),
    )

    text("Coach")
    text("Coach:", 0, substring = true)
    text("\u201C", 0, substring = true)
    text("Shoulder hurts", 0)
  }

  @Test
  fun `manual edit shows only the manual source label`() {
    setContent(
      sampleDetailContent.copy(
        edits =
          listOf(
            EditUi(
              LocalDateTime.of(2026, 12, 28, 9, 12),
              EditSource.Manual,
              null,
              listOf(EditChangeUi.ItemRemoved("Overhead press")),
            ),
          ),
      ),
    )

    text("Manual")
    text("Coach", 0)
    text("Shoulder hurts", 0)
    text("Coach:", 0, substring = true)
    text("\u201C", 0, substring = true)
  }

  @Test
  fun `error state shows the message and returns back`() {
    var backs = 0
    compose.setContent {
      AppTheme {
        Surface {
          HistoryDetailScreen(
            HistoryDetailUiState.Error("Check your connection and try again."),
            { backs++ },
          )
        }
      }
    }

    text("Check your connection and try again.")
    text(label(R.string.history_detail_error_title))
    compose.onNodeWithText(label(R.string.history_detail_back)).performClick()

    assertEquals(1, backs)
  }

  @Test
  fun `connected error state shows the resource text not the exception message`() {
    val viewModel =
      HistoryDetailViewModel(
        completedWorkout.id,
        FakeWorkouts(failure = IllegalStateException("synthetic read failure")),
        FakeCatalog(),
        historyZone,
      )

    compose.setContent { AppTheme { Surface { HistoryDetailRoute(viewModel, {}) } } }
    compose.waitForIdle()

    text(label(R.string.history_detail_error_body))
    text("synthetic read failure", 0)
  }

  @Test
  fun `not found state returns back`() {
    var backs = 0
    compose.setContent {
      AppTheme { Surface { HistoryDetailScreen(HistoryDetailUiState.NotFound, { backs++ }) } }
    }

    text(label(R.string.history_detail_not_found_title))
    compose.onNodeWithText(label(R.string.history_detail_back)).performClick()

    assertEquals(1, backs)
  }

  @Test
  fun `repeated exercise names in one block render every row`() {
    val strength = sampleDetailContent.blocks.first()
    val squat = strength.items.first()
    setContent(
      sampleDetailContent.copy(
        blocks =
          listOf(
            strength.copy(items = listOf(squat, squat.copy(sets = listOf(SetFact(null, 8, null))))),
          ),
      ),
    )

    text("Back squat", 2)
    text("Done", 2)
    assertEquals(1, chipDescriptions("8 reps"))
  }

  @Test
  fun `back callback is invoked once`() {
    var backs = 0
    compose.setContent {
      AppTheme { Surface { HistoryDetailScreen(sampleDetailContent, { backs++ }) } }
    }

    compose.onNodeWithContentDescription(label(R.string.history_detail_back)).performClick()

    assertEquals(1, backs)
  }

  @Test
  fun `delete action is shown only for history workouts`() {
    val action = label(R.string.history_detail_delete)
    var state by mutableStateOf<HistoryDetailUiState>(sampleDetailContent)
    compose.setContent { AppTheme { Surface { HistoryDetailScreen(state, {}) } } }

    compose.onNodeWithContentDescription(action).assertIsDisplayed()
    state = sampleDetailContent.copy(status = WorkoutStatus.Cancelled)
    compose.waitForIdle()
    compose.onNodeWithContentDescription(action).assertIsDisplayed()

    state = sampleDetailContent.copy(status = WorkoutStatus.Generated)
    compose.waitForIdle()
    compose.onNodeWithContentDescription(action).assertDoesNotExist()

    state = sampleDetailContent.copy(status = WorkoutStatus.InProgress)
    compose.waitForIdle()
    compose.onNodeWithContentDescription(action).assertDoesNotExist()
  }

  @Test
  fun `confirmation uses resource texts and routes both buttons`() {
    var dismissed = 0
    var confirmed = 0
    compose.setContent {
      AppTheme {
        Surface {
          HistoryDetailScreen(
            sampleDetailContent.copy(deleteConfirmation = true),
            {},
            onDismissDelete = { dismissed++ },
            onConfirmDelete = { confirmed++ },
          )
        }
      }
    }

    text(label(R.string.history_detail_delete_title))
    text(label(R.string.history_detail_delete_body))
    text(label(R.string.history_detail_delete_confirm))
    text(label(R.string.history_detail_delete_cancel))
    text("...", 0)
    text("\u2026", 0)
    compose.onNodeWithText(label(R.string.history_detail_delete_cancel)).performClick()
    assertEquals(1, dismissed)
    assertEquals(0, confirmed)
    compose.onNodeWithText(label(R.string.history_detail_delete_confirm)).performClick()
    assertEquals(1, confirmed)
  }

  @Test
  fun `failed delete keeps the confirmation and shows the resource error`() {
    compose.setContent {
      AppTheme {
        Surface {
          HistoryDetailScreen(
            sampleDetailContent.copy(deleteConfirmation = true, deleteError = true),
            {},
          )
        }
      }
    }

    text(label(R.string.history_detail_delete_title))
    text(label(R.string.history_detail_delete_error))
    text(label(R.string.history_detail_delete_confirm))
    text(label(R.string.history_detail_delete_cancel))
  }

  @Test
  fun `connected card opens confirmation on click and goes back after deleting`() {
    val workouts = FakeWorkouts(listOf(completedWorkout))
    val viewModel =
      HistoryDetailViewModel(completedWorkout.id, workouts, FakeCatalog(), historyZone)
    var backs = 0
    compose.setContent {
      AppTheme { Surface { HistoryDetailRoute(viewModel, { backs++ }) } }
    }
    compose.waitForIdle()

    compose.onNodeWithContentDescription(label(R.string.history_detail_delete)).performClick()
    compose.waitForIdle()
    text(label(R.string.history_detail_delete_title))

    compose.onNodeWithText(label(R.string.history_detail_delete_cancel)).performClick()
    compose.waitForIdle()
    text(label(R.string.history_detail_delete_title), 0)
    assertEquals(emptyList<String>(), workouts.deletions)
    assertEquals(0, backs)

    compose.onNodeWithContentDescription(label(R.string.history_detail_delete)).performClick()
    compose.waitForIdle()
    compose.onNodeWithText(label(R.string.history_detail_delete_confirm)).performClick()
    compose.waitForIdle()
    assertEquals(listOf(completedWorkout.id), workouts.deletions)
    assertEquals(1, backs)
  }

  private fun setContent(state: HistoryDetailUiState) {
    compose.setContent { AppTheme { Surface { HistoryDetailScreen(state, {}) } } }
  }

  private fun text(value: String, count: Int = 1, substring: Boolean = false) {
    compose.onAllNodesWithText(value, substring = substring).assertCountEquals(count)
  }

  /** Chips merge into the item row, so count their spoken values inside that node. */
  private fun chipDescriptions(value: String) =
    compose.onAllNodesWithContentDescription(value).fetchSemanticsNodes().maxOfOrNull { node ->
      node.config[SemanticsProperties.ContentDescription].count { it == value }
    } ?: 0

  private fun label(resId: Int, vararg args: Any): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId, *args)
}
