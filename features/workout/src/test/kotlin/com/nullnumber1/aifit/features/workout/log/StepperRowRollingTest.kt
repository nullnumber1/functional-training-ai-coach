package com.nullnumber1.aifit.features.workout.log

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class StepperRowRollingTest {

  @get:Rule val compose = createComposeRule()

  private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
  private val previousScale = animatorDurationScale(resolver)

  @After
  fun restoreScale() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, previousScale)
  }

  @Test
  fun `stepper row rolls the last digit from ten to eleven`() {
    useScale(1f)
    compose.mainClock.autoAdvance = false
    var value by mutableStateOf("10")
    compose.setContent { AppTheme { StepperRow("Reps", value, {}, {}) } }
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()
    compose.onAllNodesWithText("10").assertCountEquals(1)

    value = "11"
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()

    // Only the last digit changes: the outgoing "0" and incoming "1" coexist in that slot,
    // while the leading "1" never animates. A plain Text would drop "0" at once.
    compose.onAllNodesWithText("0", useUnmergedTree = true).assertCountEquals(1)
    compose.onAllNodesWithText("1", useUnmergedTree = true).assertCountEquals(2)
  }

  @Test
  fun `zero animator scale swaps the stepper value at once`() {
    useScale(0f)
    var value by mutableStateOf("10")
    compose.setContent { AppTheme { StepperRow("Reps", value, {}, {}) } }

    value = "11"
    compose.waitForIdle()

    compose.onNodeWithText("11").assertIsDisplayed()
    compose.onAllNodesWithText("0", useUnmergedTree = true).assertCountEquals(0)
  }

  private fun useScale(scale: Float) {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, scale)
  }
}
