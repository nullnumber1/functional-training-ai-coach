package com.nullnumber1.aifit.features.history

import android.content.Context
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.ui.R as CoreR
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import com.nullnumber1.aifit.features.history.list.HistoryListUiState
import com.nullnumber1.aifit.features.history.list.HistoryRowUi
import com.nullnumber1.aifit.features.history.progress.ProgressUiState
import com.nullnumber1.aifit.features.history.progress.sampleProgress
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The segment switch changes the content in place, without a new route or a title change. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class HistorySwitcherTest {

  @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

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
  fun `scroll positions survive switching back and forth`() {
    val listScroll = LazyListState()
    val progressScroll = ScrollState(0)
    var view by mutableStateOf(HistoryView.Workouts)
    compose.setContent {
      AppTheme {
        HistorySwitcherScreen(
          view = view,
          onSelectView = { view = it },
          listState = HistoryListUiState.Content(manyRows()),
          progressState = sampleProgress,
          onOpen = {},
          onSelectExercise = {},
          onRetryLoad = {},
          listScrollState = listScroll,
          progressScrollState = progressScroll,
        )
      }
    }

    compose.onNode(hasScrollAction()).performScrollToNode(hasText("Workout 29"))
    compose.waitForIdle()
    val listOffset = listScroll.firstVisibleItemIndex
    assertTrue(listOffset > 0, "the workouts list did not scroll: $listOffset")

    compose.runOnIdle { view = HistoryView.Progress }
    compose.waitForIdle()
    compose.onNodeWithText(label(R.string.progress_metcons)).performScrollTo()
    compose.waitForIdle()
    val progressOffset = progressScroll.value
    assertTrue(progressOffset > 0, "the progress view did not scroll: $progressOffset")

    compose.runOnIdle { view = HistoryView.Workouts }
    compose.waitForIdle()
    compose.runOnIdle { view = HistoryView.Progress }
    compose.waitForIdle()
    assertEquals(progressOffset, progressScroll.value)

    compose.runOnIdle { view = HistoryView.Workouts }
    compose.waitForIdle()
    assertEquals(listOffset, listScroll.firstVisibleItemIndex)
  }

  @Test
  fun `a tap on an exercise in Progress reports its id`() {
    val selected = mutableListOf<String>()
    showProgress(sampleProgress, onSelectExercise = { selected += it })

    compose.onNodeWithText("Bench press").performScrollTo().performClick()

    assertEquals(listOf("bench-press"), selected)
  }

  @Test
  fun `Retry in the Progress error reports a retry`() {
    var retries = 0
    showProgress(ProgressUiState.Error, onRetryLoad = { retries++ })

    compose.onNodeWithText(label(CoreR.string.error_state_retry)).performClick()

    assertEquals(1, retries)
  }

  private fun showProgress(
    state: ProgressUiState,
    onSelectExercise: (String) -> Unit = {},
    onRetryLoad: () -> Unit = {},
  ) {
    compose.setContent {
      AppTheme {
        HistorySwitcherScreen(
          view = HistoryView.Progress,
          onSelectView = {},
          listState = HistoryListUiState.Loading,
          progressState = state,
          onOpen = {},
          onSelectExercise = onSelectExercise,
          onRetryLoad = onRetryLoad,
        )
      }
    }
  }

  /** Enough rows for the list to scroll at the test screen height. */
  private fun manyRows(): List<HistoryRowUi> =
    List(30) { index ->
      HistoryRowUi(
        id = "row-$index",
        date = LocalDate.of(2026, 12, 28).minusDays(index.toLong()),
        title = "Workout $index",
        durationMinutes = 45,
        blockKinds = listOf(BlockKind.Strength),
        effort = 7,
        status = WorkoutStatus.Completed,
      )
    }

  private fun label(resId: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId)
}
