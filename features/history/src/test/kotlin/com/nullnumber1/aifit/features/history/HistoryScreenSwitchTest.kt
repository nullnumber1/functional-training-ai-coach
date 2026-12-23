package com.nullnumber1.aifit.features.history

import android.content.Context
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import com.nullnumber1.aifit.features.history.list.HistoryListUiState
import com.nullnumber1.aifit.features.history.list.sampleHistoryRows
import com.nullnumber1.aifit.features.history.progress.sampleProgress
import kotlin.test.assertEquals
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** History keeps the top bar while the segment changes the content, also on the system back. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class HistoryScreenSwitchTest {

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
  fun `selecting progress keeps the History title and shows no back icon`() {
    compose.setContent { AppTheme { Surface { HistoryHost() } } }
    val progressLabel = label(R.string.history_view_progress)
    val switch = SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup)
    val switchBefore = compose.onNode(switch).fetchSemanticsNode().boundsInRoot

    compose.onNodeWithText(progressLabel, substring = true).performClick()

    compose.onNodeWithText(label(R.string.history_title)).assertIsDisplayed()
    compose.onNodeWithContentDescription(label(R.string.progress_back)).assertDoesNotExist()
    compose.onNodeWithText(label(R.string.progress_attendance)).assertIsDisplayed()
    compose.onNodeWithText("Morning strength").assertDoesNotExist()
    val switchAfter = compose.onNode(switch).fetchSemanticsNode().boundsInRoot
    assertEquals(switchBefore, switchAfter)
  }

  @Test
  fun `system back from progress returns to the workouts view`() {
    compose.setContent { AppTheme { Surface { HistoryHost() } } }
    compose.onNodeWithText(label(R.string.history_view_progress), substring = true).performClick()
    compose.onNodeWithText(label(R.string.progress_attendance)).assertIsDisplayed()

    compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
    compose.waitForIdle()

    compose.onNodeWithText(label(R.string.progress_attendance)).assertDoesNotExist()
    compose.onNodeWithText("Morning strength").assertIsDisplayed()
    compose.onNodeWithText(label(R.string.history_title)).assertIsDisplayed()
  }

  /** Owns the selected view, as the navigation host of the app does. */
  @Composable
  private fun HistoryHost() {
    var view by remember { mutableStateOf(HistoryView.Workouts) }
    HistorySwitcherScreen(
      view = view,
      onSelectView = { view = it },
      listState = HistoryListUiState.Content(sampleHistoryRows),
      progressState = sampleProgress,
      onOpen = {},
      onSelectExercise = {},
      onRetryLoad = {},
    )
  }

  private fun label(resId: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId)
}
