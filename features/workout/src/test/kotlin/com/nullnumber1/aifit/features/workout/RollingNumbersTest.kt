package com.nullnumber1.aifit.features.workout

import android.content.Context
import android.provider.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import com.nullnumber1.aifit.features.workout.edit.Stepper
import com.nullnumber1.aifit.features.workout.log.SetLogTable
import com.nullnumber1.aifit.features.workout.log.SetRowUi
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
  fun `logged dose rolls the reps digit when the fact changes`() {
    useScale(1f)
    compose.mainClock.autoAdvance = false
    var row by mutableStateOf(loggedRow(8))
    compose.setContent { AppTheme { SetLogTable(listOf(row), onTap = {}, onLongPress = {}) } }
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()
    compose.onAllNodesWithContentDescription("8 reps", useUnmergedTree = true).assertCountEquals(1)

    row = loggedRow(9)
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()

    compose.onAllNodesWithContentDescription("8 reps", useUnmergedTree = true).assertCountEquals(0)
    compose.onAllNodesWithContentDescription("9 reps", useUnmergedTree = true).assertCountEquals(1)
    // Both digits are composed while the old one slides out; a plain Text would drop the old one.
    compose.onAllNodesWithText("8", useUnmergedTree = true).assertCountEquals(1)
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
  fun `table dose chips are announced once by their spoken phrase`() {
    useScale(0f)
    compose.setContent {
      AppTheme { SetLogTable(listOf(loggedRow(8)), onTap = {}, onLongPress = {}) }
    }
    compose.waitForIdle()

    // The merged tree is what TalkBack reads: number and unit children must not be repeated.
    compose.onAllNodesWithContentDescription("8 reps").assertCountEquals(1)
    compose.onAllNodesWithText("8").assertCountEquals(0)
    compose.onAllNodesWithText("\u00A0reps").assertCountEquals(0)
    compose.onAllNodesWithText("5 reps").assertCountEquals(0)
  }

  @Test
  fun `zero animator scale shows the new logged dose at once`() {
    useScale(0f)
    var row by mutableStateOf(loggedRow(8))
    compose.setContent { AppTheme { SetLogTable(listOf(row), onTap = {}, onLongPress = {}) } }

    row = loggedRow(9)
    compose.waitForIdle()

    compose.onAllNodesWithContentDescription("9 reps", useUnmergedTree = true).assertCountEquals(1)
    compose.onAllNodesWithContentDescription("8 reps", useUnmergedTree = true).assertCountEquals(0)
  }

  @Test
  fun `logged dose numbers keep the chip content color`() {
    useScale(1f)
    var contentColor by mutableStateOf(Color.Unspecified)
    compose.setContent {
      AppTheme {
        contentColor = MaterialTheme.colorScheme.onPrimary
        SetLogTable(listOf(loggedRow(8)), onTap = {}, onLongPress = {})
      }
    }

    assertEquals(contentColor, laidOutColor("8"))
    assertEquals(contentColor, laidOutColor("\u00A0reps"))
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

  @Test
  fun `logged dose keeps its spoken text after rolling`() {
    useScale(1f)
    compose.mainClock.autoAdvance = false
    var row by mutableStateOf(loggedRow(8))
    compose.setContent { AppTheme { SetLogTable(listOf(row), onTap = {}, onLongPress = {}) } }
    compose.onAllNodesWithContentDescription("8 reps", useUnmergedTree = true).assertCountEquals(1)

    row = loggedRow(9)
    compose.waitForIdle()
    compose.mainClock.advanceTimeBy(1000)
    compose.waitForIdle()

    compose.onAllNodesWithContentDescription("9 reps", useUnmergedTree = true).assertCountEquals(1)
    compose.onAllNodesWithContentDescription("60 kg", useUnmergedTree = true).assertCountEquals(2)
  }

  private fun laidOutColor(text: String): Color {
    val node =
      compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().single {
        it.config.getOrNull(SemanticsActions.GetTextLayoutResult) != null
      }
    val results = mutableListOf<TextLayoutResult>()
    check(node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results) == true)
    return results.single().layoutInput.style.color
  }

  private fun loggedRow(reps: Int) = SetRowUi(0, 0, "Back squat", 60.0, 5, 60.0, reps, true)

  private fun useScale(scale: Float) {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, scale)
  }
}
