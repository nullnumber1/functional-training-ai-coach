package com.nullnumber1.aifit.features.history

import android.content.Context
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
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
import kotlin.test.assertEquals
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The public History entry keeps the top bar while the segment changes the content. These checks
 * use only the API that exists before the in-place switch, so they fail on the old behaviour.
 */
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
    compose.setContent { AppTheme { Surface { HistoryScreen() } } }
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
    compose.setContent { AppTheme { Surface { HistoryScreen() } } }
    compose.onNodeWithText(label(R.string.history_view_progress), substring = true).performClick()
    compose.onNodeWithText(label(R.string.progress_attendance)).assertIsDisplayed()

    compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
    compose.waitForIdle()

    compose.onNodeWithText(label(R.string.progress_attendance)).assertDoesNotExist()
    compose.onNodeWithText("Morning strength").assertIsDisplayed()
    compose.onNodeWithText(label(R.string.history_title)).assertIsDisplayed()
  }

  private fun label(resId: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId)
}
