package com.nullnumber1.aifit.features.history.list

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.HistorySwitcherScreen
import com.nullnumber1.aifit.features.history.HistoryView
import com.nullnumber1.aifit.features.history.PlaceLabel
import com.nullnumber1.aifit.features.history.R
import com.nullnumber1.aifit.features.history.progress.ProgressUiState
import com.nullnumber1.aifit.features.history.vm.placeLabelOf
import java.time.LocalDate
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class HistoryListSemanticsTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `effort announces its scale while status stays a plain label`() {
    val rows =
      listOf(
        HistoryRowUi(
          "done",
          LocalDate.of(2026, 12, 28),
          "Morning strength",
          58,
          listOf(BlockKind.Strength),
          7,
          WorkoutStatus.Completed,
        ),
        HistoryRowUi(
          "active",
          LocalDate.of(2026, 12, 22),
          "Push day",
          44,
          listOf(BlockKind.Strength),
          null,
          WorkoutStatus.InProgress,
        ),
        HistoryRowUi(
          "planned",
          LocalDate.of(2026, 12, 20),
          "Recovery flow",
          30,
          listOf(BlockKind.Mobility),
          null,
          WorkoutStatus.Completed,
        ),
      )
    compose.setContent {
      AppTheme { Surface { Workouts(HistoryListUiState.Content(rows)) } }
    }

    compose
      .onNodeWithContentDescription(label(R.string.history_effort_description, 7, EFFORT_MAX))
      .assertExists()
    compose
      .onNodeWithText(label(R.string.history_effort_label), substring = true)
      .assertDoesNotExist()
    compose.onNodeWithText(label(R.string.history_status_in_progress)).assertExists()
    // Every row carries its status badge, effort or not.
    compose.onAllNodesWithText(label(R.string.history_status_completed)).assertCountEquals(2)
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `effort chip is announced once in Russian`() {
    compose.setContent {
      AppTheme {
        Surface {
          Workouts(HistoryListUiState.Content(listOf(sampleHistoryRows.first())))
        }
      }
    }
    compose
      .onNodeWithContentDescription(label(R.string.history_effort_description, 7, 10))
      .assertExists()
    // DoseChip speaks through a content description, so the duplicate would show up there.
    val chip = label(R.string.history_effort_label)
    compose.onAllNodes(hasContentDescription(chip, substring = true)).assertCountEquals(0)
    compose.onAllNodesWithText(chip, substring = true, useUnmergedTree = true).assertCountEquals(1)
  }

  @Test
  fun `duration is a chip beside effort while supporting keeps only the date`() {
    val rows =
      listOf(
        HistoryRowUi(
          "done",
          LocalDate.of(2026, 12, 28),
          "Morning strength",
          47,
          listOf(BlockKind.Strength),
          7,
          WorkoutStatus.Completed,
        ),
        HistoryRowUi(
          "planned",
          LocalDate.of(2026, 12, 27),
          "Recovery flow",
          null,
          listOf(BlockKind.Mobility),
          3,
          WorkoutStatus.Generated,
        ),
      )
    compose.setContent {
      AppTheme { Surface { Workouts(HistoryListUiState.Content(rows)) } }
    }

    compose.onNodeWithText("Dec 28").assertExists()
    compose.onNodeWithText("Dec 27").assertExists()
    compose.onNodeWithText("Dec 28 \u00B7 47 min").assertDoesNotExist()
    compose.onNodeWithText("\u00B7", substring = true).assertDoesNotExist()
    compose.onNodeWithContentDescription("47 min").assertExists()
    compose
      .onNodeWithContentDescription(label(R.string.history_effort_description, 7, EFFORT_MAX))
      .assertExists()
    compose
      .onNodeWithContentDescription(label(R.string.history_effort_description, 3, EFFORT_MAX))
      .assertExists()
  }

  @Test
  fun `each row shows the place of its workout`() {
    val rows =
      listOf(
        HistoryRowUi(
          id = "gym-session",
          date = LocalDate.of(2026, 12, 28),
          title = "Morning strength",
          durationMinutes = 58,
          blockKinds = listOf(BlockKind.Strength),
          effort = null,
          status = WorkoutStatus.Completed,
          place = PlaceLabel.DefaultPlace,
        ),
        HistoryRowUi(
          id = "run",
          date = LocalDate.of(2026, 12, 22),
          title = "Easy run",
          durationMinutes = null,
          blockKinds = emptyList(),
          effort = null,
          status = WorkoutStatus.Completed,
          place = PlaceLabel.Named("Outdoors"),
        ),
      )
    compose.setContent {
      AppTheme { Surface { Workouts(HistoryListUiState.Content(rows)) } }
    }

    compose.onNodeWithText("Gym", useUnmergedTree = true).assertExists()
    compose.onNodeWithText("Outdoors", useUnmergedTree = true).assertExists()
    compose
      .onAllNodesWithContentDescription(label(R.string.history_place), useUnmergedTree = true)
      .assertCountEquals(2)
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `the default gym reads Зал while a renamed place is shown as typed`() {
    val rows =
      listOf(
        HistoryRowUi(
          id = "gym-session",
          date = LocalDate.of(2026, 12, 28),
          title = "Morning strength",
          durationMinutes = 58,
          blockKinds = listOf(BlockKind.Strength),
          effort = null,
          status = WorkoutStatus.Completed,
          place = PlaceLabel.DefaultPlace,
        ),
        HistoryRowUi(
          id = "home-session",
          date = LocalDate.of(2026, 12, 22),
          title = "Easy strength",
          durationMinutes = 44,
          blockKinds = listOf(BlockKind.Strength),
          effort = null,
          status = WorkoutStatus.Completed,
          place = PlaceLabel.Named("Домашний зал"),
        ),
      )
    compose.setContent {
      AppTheme { Surface { Workouts(HistoryListUiState.Content(rows)) } }
    }

    compose.onNodeWithText("Зал", useUnmergedTree = true).assertExists()
    compose.onNodeWithText("Домашний зал", useUnmergedTree = true).assertExists()
    compose.onNodeWithText("Gym", useUnmergedTree = true).assertDoesNotExist()
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `a generated-id place stored as Gym shows the Russian gym label`() {
    val placeId = "5584fbdc-1c2d-4e3f-9a1b-7d8e9f0a1b2c"
    val label = placeLabelOf(placeId, mapOf(placeId to "Gym"), mapOf(placeId to PlaceType.Gym))
    assertEquals(PlaceLabel.Named("Gym", PlaceType.Gym), label)
    val rows =
      listOf(
        HistoryRowUi(
          id = "gym-session",
          date = LocalDate.of(2026, 12, 28),
          title = "Morning strength",
          durationMinutes = 58,
          blockKinds = listOf(BlockKind.Strength),
          effort = null,
          status = WorkoutStatus.Completed,
          place = label,
        ),
      )
    compose.setContent {
      AppTheme { Surface { Workouts(HistoryListUiState.Content(rows)) } }
    }

    compose.onNodeWithText("Зал", useUnmergedTree = true).assertExists()
    compose.onNodeWithText("Gym", useUnmergedTree = true).assertDoesNotExist()
  }

  @Test
  fun `a row without a place shows no place label`() {
    val row =
      HistoryRowUi(
        id = "unknown",
        date = LocalDate.of(2026, 12, 28),
        title = "Morning strength",
        durationMinutes = 58,
        blockKinds = listOf(BlockKind.Strength),
        effort = null,
        status = WorkoutStatus.Completed,
        place = null,
      )
    compose.setContent {
      AppTheme { Surface { Workouts(HistoryListUiState.Content(listOf(row))) } }
    }

    compose
      .onAllNodesWithContentDescription(label(R.string.history_place), useUnmergedTree = true)
      .assertCountEquals(0)
    compose.onNodeWithText("Gym").assertDoesNotExist()
    compose.onNodeWithText("Outdoors").assertDoesNotExist()
  }

  @Test
  fun `view switch counts rows and opens progress only from the unchecked option`() {
    val selected = mutableListOf<HistoryView>()
    compose.setContent {
      AppTheme {
        Surface {
          Workouts(
            HistoryListUiState.Content(sampleHistoryRows),
            onSelectView = { selected += it },
          )
        }
      }
    }

    val workouts = label(R.string.history_view_workouts)
    val progress = label(R.string.history_view_progress)
    compose.onNodeWithText(workouts, substring = true).assertIsSelected()
    compose.onNodeWithText(progress, substring = true).assertIsNotSelected()
    compose
      .onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup))
      .assertExists()
    compose.onNodeWithText(sampleHistoryRows.size.toString()).assertExists()

    compose.onNodeWithText(workouts, substring = true).performClick()
    compose.onNodeWithText(progress, substring = true).performClick()
    assertEquals(listOf(HistoryView.Progress), selected)
  }

  @Test
  fun `error state explains the failed read`() {
    compose.setContent {
      AppTheme { Surface { Workouts(HistoryListUiState.Error) } }
    }

    compose.onNodeWithText(label(R.string.history_list_error_title)).assertExists()
    compose.onNodeWithText(label(R.string.history_list_error_body)).assertExists()
  }

  @Composable
  private fun Workouts(state: HistoryListUiState, onSelectView: (HistoryView) -> Unit = {}) {
    HistorySwitcherScreen(
      view = HistoryView.Workouts,
      onSelectView = onSelectView,
      listState = state,
      progressState = ProgressUiState.Loading,
      onOpen = {},
      onSelectExercise = {},
      onRetryLoad = {},
    )
  }

  private fun label(resId: Int, vararg args: Any): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId, *args)

  private companion object {
    const val EFFORT_MAX = 10
  }
}
