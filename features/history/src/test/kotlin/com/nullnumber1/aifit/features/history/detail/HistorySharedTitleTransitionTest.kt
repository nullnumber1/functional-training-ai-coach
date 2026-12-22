package com.nullnumber1.aifit.features.history.detail

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.motion.LocalSharedTransitionScope
import com.nullnumber1.aifit.core.ui.motion.SharedTitleSemantics
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import com.nullnumber1.aifit.features.history.HistorySwitcherScreen
import com.nullnumber1.aifit.features.history.HistoryView
import com.nullnumber1.aifit.features.history.list.HistoryListUiState
import com.nullnumber1.aifit.features.history.list.sampleHistoryRows
import com.nullnumber1.aifit.features.history.progress.ProgressUiState
import com.nullnumber1.aifit.navigation.Destination
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** One shared-element pair: the history row title and the card header title. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class HistorySharedTitleTransitionTest {

  @get:Rule val compose = createComposeRule()

  private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
  private val previousScale = animatorDurationScale(resolver)

  @After
  fun restoreSystemScale() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, previousScale)
  }

  @Test
  fun `the title animates between the row and the card header`() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    compose.mainClock.autoAdvance = false
    compose.setContent {
      AppTheme {
        SharedTransitionLayout {
          CompositionLocalProvider(LocalSharedTransitionScope provides this) {
            val backStack = rememberNavBackStack(Destination.History)
            NavDisplay(
              backStack = backStack,
              onBack = { backStack.removeLastOrNull() },
              entryProvider =
                entryProvider<NavKey> {
                  entry<Destination.History> {
                    HistorySwitcherScreen(
                      view = HistoryView.Workouts,
                      onSelectView = {},
                      listState = HistoryListUiState.Content(listOf(sampleHistoryRows.first())),
                      progressState = ProgressUiState.Loading,
                      onOpen = { backStack.add(Destination.HistoryDetail(it)) },
                      onSelectExercise = {},
                      onRetryLoad = {},
                    )
                  }
                  entry<Destination.HistoryDetail> { HistoryDetailScreen(sampleDetailContent, {}) }
                },
            )
          }
        }
      }
    }
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()
    val row = compose.onNodeWithText(TITLE).fetchSemanticsNode()
    assertEquals(true, row.config[SharedTitleSemantics.Active])
    val rowTop = row.boundsInRoot.top

    compose.onNodeWithText(TITLE).performClick()
    compose.mainClock.advanceTimeByFrame()
    val during = compose.runWithoutImplicitWait {
      compose.onAllNodesWithText(TITLE).fetchSemanticsNodes()
    }
    assertEquals("title is not shared: found ${during.size} nodes", 1, during.size)
    val movingTop = during.single().boundsInRoot.top

    compose.mainClock.advanceTimeBy(SETTLE_MS)
    // A duplicate shared key keeps producing frames forever; the nav must reach a quiet state.
    compose.mainClock.autoAdvance = true
    compose.waitForIdle()
    val header = compose.onNodeWithText(TITLE).fetchSemanticsNode()
    assertEquals(true, header.config[SharedTitleSemantics.Active])
    val headerTop = header.boundsInRoot.top

    assertTrue("expected the title above the row, got $movingTop and $rowTop", movingTop < rowTop)
    assertTrue(
      "expected the title below the header, got $movingTop and $headerTop",
      movingTop > headerTop,
    )
  }

  @Test
  fun `the history list renders without the shared transition wrapper`() {
    compose.setContent {
      AppTheme {
        HistorySwitcherScreen(
          view = HistoryView.Workouts,
          onSelectView = {},
          listState = HistoryListUiState.Content(listOf(sampleHistoryRows.first())),
          progressState = ProgressUiState.Loading,
          onOpen = {},
          onSelectExercise = {},
          onRetryLoad = {},
        )
      }
    }
    compose.onNodeWithText(TITLE).assertExists()
  }

  @Test
  fun `the history card renders without the shared transition wrapper`() {
    compose.setContent { AppTheme { HistoryDetailScreen(sampleDetailContent, {}) } }
    compose.onNodeWithText(TITLE).assertExists()
  }

  private companion object {
    const val TITLE = "Morning strength"
    const val SETTLE_MS = 5000L
  }
}
