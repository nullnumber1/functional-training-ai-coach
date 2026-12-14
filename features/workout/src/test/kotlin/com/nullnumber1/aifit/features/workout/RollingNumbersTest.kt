package com.nullnumber1.aifit.features.workout

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import com.nullnumber1.aifit.features.workout.edit.Stepper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RollingNumbersTest {

  @get:Rule val compose = createComposeRule()

  private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
  private val previousScale = animatorDurationScale(resolver)

  @After
  fun restoreScale() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, previousScale)
  }

  @Test
  fun `stepper rolls the last digit when the value changes`() {
    useScale(1f)
    compose.mainClock.autoAdvance = false
    var value by mutableStateOf("40")
    compose.setContent { AppTheme { Stepper("Weight", value, {}, {}) } }
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()
    compose.onAllNodesWithText("40", useUnmergedTree = true).assertCountEquals(1)

    value = "42"
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()

    compose.onAllNodesWithText("42", useUnmergedTree = true).assertCountEquals(1)
  }

  @Test
  fun `stepper keeps the outgoing digit composed while the new one rolls in`() {
    useScale(1f)
    compose.mainClock.autoAdvance = false
    var value by mutableStateOf("8")
    compose.setContent { AppTheme { Stepper("Reps", value, {}, {}) } }
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()
    drawnDigit("8").assertCountEquals(1)

    value = "9"
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()

    drawnDigit("9").assertCountEquals(1)
    // Both digits are composed while the old one slides out; a plain Text would drop the old one.
    drawnDigit("8").assertCountEquals(1)
  }

  @Test
  fun `unit bearing stepper rolls its number while the unit wraps`() {
    useScale(1f)
    compose.mainClock.autoAdvance = false
    var value by mutableStateOf("45 s")
    compose.setContent { AppTheme { Stepper("Work", value, {}, {}) } }
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()
    compose.onMergedText("45 s").assertIsDisplayed()
    // At the normal font size a short unit stays on the number's line, as a plain value does.
    val number = compose.onNodeWithText("45", useUnmergedTree = true).fetchSemanticsNode()
    val unit = compose.onNodeWithText("s", useUnmergedTree = true).fetchSemanticsNode()
    assertTrue(unit.boundsInRoot.left >= number.boundsInRoot.right)
    assertTrue(unit.boundsInRoot.top < number.boundsInRoot.bottom)

    value = "46 s"
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()

    compose.onAllNodesWithText("5", useUnmergedTree = true).assertCountEquals(1)
    compose.onAllNodesWithText("6", useUnmergedTree = true).assertCountEquals(1)
    compose.onAllNodesWithText("s", useUnmergedTree = true).assertCountEquals(1)
  }

  @Test
  fun `zero animator scale shows the new stepper value at once`() {
    useScale(0f)
    var value by mutableStateOf("40")
    compose.setContent { AppTheme { Stepper("Weight", value, {}, {}) } }

    value = "42"
    compose.waitForIdle()

    compose.onNodeWithText("42").assertIsDisplayed()
    compose.onAllNodesWithText("40", useUnmergedTree = true).assertCountEquals(0)
  }

  @Test
  fun `stepper value is announced as one number`() {
    useScale(1f)
    compose.setContent { AppTheme { Stepper("Weight", "42", {}, {}) } }

    val valueNode =
      compose
        .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text))
        .fetchSemanticsNodes()
        .single()
    assertEquals(
      "42",
      valueNode.config[SemanticsProperties.Text].orEmpty().joinToString("") { it.text },
    )
  }

  /** A drawn digit, not the whole-value node that RollingText clears over its children. */
  private fun drawnDigit(digit: String) =
    compose.onAllNodes(
      hasText(digit) and SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
      useUnmergedTree = true,
    )

  private fun useScale(scale: Float) {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, scale)
  }
}
