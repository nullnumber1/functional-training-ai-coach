package com.nullnumber1.aifit.features.history.list

import android.content.Context
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.ui.R as CoreR
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.HistorySwitcherScreen
import com.nullnumber1.aifit.features.history.HistoryView
import com.nullnumber1.aifit.features.history.PlaceLabel
import com.nullnumber1.aifit.features.history.R
import com.nullnumber1.aifit.features.history.progress.ProgressUiState
import java.time.LocalDate
import kotlin.math.abs
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The place label and the chips in a history card meta row share one vertical center. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w600dp-h900dp-xxhdpi")
class HistoryCardMetaAlignmentTest {

  @get:Rule val compose = createComposeRule()

  @Test fun `English normal font meta row shares one center`() = checkAllOnOneLine()

  @Test
  @Config(fontScale = 2f)
  fun `English double font meta row shares one center`() = checkAllOnOneLine()

  @Test
  @Config(qualifiers = "ru-w600dp-h900dp-xxhdpi")
  fun `Russian normal font meta row shares one center`() = checkAllOnOneLine()

  @Test
  @Config(qualifiers = "ru-w600dp-h900dp-xxhdpi", fontScale = 2f)
  fun `Russian double font meta row shares one center`() = checkAllOnOneLine()

  /** The badge sits below the text now, so the meta row uses the full width at 411 dp. */
  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `Narrow meta row keeps all items on one centered line`() = checkAllOnOneLine()

  private fun checkAllOnOneLine() {
    show()
    val (place, duration, effort) = labels()
    val centers = listOf(centerOf(place), centerOf(duration), centerOf(effort))
    centers.forEach { center ->
      assertTrue(
        abs(center - centers.first()) <= 1f,
        "meta row items are not vertically centered: $centers",
      )
    }
  }

  private fun show() {
    compose.setContent {
      AppTheme {
        HistorySwitcherScreen(
          view = HistoryView.Workouts,
          onSelectView = {},
          listState = HistoryListUiState.Content(listOf(row())),
          progressState = ProgressUiState.Loading,
          onOpen = {},
          onSelectExercise = {},
          onRetryLoad = {},
        )
      }
    }
  }

  private fun centerOf(text: String): Float =
    compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.let {
      (it.top + it.bottom) / 2f
    }

  private fun labels(): Triple<String, String, String> {
    val context = ApplicationProvider.getApplicationContext<Context>()
    return Triple(
      context.getString(CoreR.string.place_editor_type_gym),
      "7 " + context.getString(CoreR.string.dose_unit_minutes),
      context.getString(R.string.history_effort_label) + " 7",
    )
  }

  private fun row() =
    HistoryRowUi(
      id = "meta",
      date = LocalDate.of(2026, 12, 28),
      title = "Workout",
      durationMinutes = 7,
      blockKinds = listOf(BlockKind.Strength),
      effort = 7,
      status = WorkoutStatus.Completed,
      place = PlaceLabel.DefaultPlace,
    )
}
