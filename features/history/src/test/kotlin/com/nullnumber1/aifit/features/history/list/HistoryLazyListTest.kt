package com.nullnumber1.aifit.features.history.list

import android.content.Context
import android.provider.Settings
import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import com.nullnumber1.aifit.features.history.HistorySwitcherScreen
import com.nullnumber1.aifit.features.history.HistoryView
import com.nullnumber1.aifit.features.history.progress.ProgressUiState
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * A long history must compose a window of rows, not every workout, while all rows stay reachable.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class HistoryLazyListTest {

  @get:Rule val compose = createComposeRule()

  private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
  private val previousScale = animatorDurationScale(resolver)

  @Before
  fun skipEntranceMotion() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
  }

  @After
  fun restoreSystemScale() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, previousScale)
  }

  @Test
  fun `only a window of rows is composed and the last row is reachable by scrolling`() {
    // 300 rows across 25 months. The titles exist in both the eager and the lazy version, so this
    // fails on the old code because all 300 rows were composed, not because a seam is missing.
    val rows =
      (0 until 300).map { index ->
        row(
          id = "row_$index",
          date =
            FIRST_DATE.plusMonths((index / MONTH_SIZE).toLong())
              .plusDays((index % MONTH_SIZE).toLong()),
          title = "Workout $index",
        )
      }
    setContent(rows)

    val initial =
      compose.onAllNodes(hasText("Workout ", substring = true)).fetchSemanticsNodes().size
    check(initial < 60) { "composed all $initial rows on the first frame" }

    compose.onNode(hasScrollAction()).performScrollToNode(hasText("Workout 299"))
    compose.onNodeWithText("Workout 299").assertIsDisplayed()
  }

  @Test
  fun `the gap to the next month header keeps the section spacing`() {
    setContent(
      listOf(
        row("newest", LocalDate.of(2026, 12, 3), "Newest workout"),
        row("older", LocalDate.of(2026, 11, 3), "Older workout"),
      ),
    )

    val lastRowBottom =
      compose.onAllNodesWithTag(HISTORY_ROW_TAG)[0].fetchSemanticsNode().boundsInRoot.bottom
    val nextHeaderTop =
      compose.onAllNodesWithTag(HISTORY_MONTH_HEADER_TAG)[1].fetchSemanticsNode().boundsInRoot.top
    val expected = with(compose.density) { AppTheme.spacing.xl.toPx() }
    assertEquals(expected, nextHeaderTop - lastRowBottom, 1f)
  }

  private fun setContent(rows: List<HistoryRowUi>) {
    compose.setContent {
      AppTheme {
        Surface {
          HistorySwitcherScreen(
            view = HistoryView.Workouts,
            onSelectView = {},
            listState = HistoryListUiState.Content(rows),
            progressState = ProgressUiState.Loading,
            onOpen = {},
            onSelectExercise = {},
            onRetryLoad = {},
          )
        }
      }
    }
    compose.waitForIdle()
  }

  private fun row(id: String, date: LocalDate, title: String) =
    HistoryRowUi(
      id,
      date,
      title,
      45,
      listOf(BlockKind.Strength),
      null,
      WorkoutStatus.Completed,
    )

  private companion object {
    val FIRST_DATE: LocalDate = LocalDate.of(2024, 1, 1)
    const val MONTH_SIZE = 12
  }
}
