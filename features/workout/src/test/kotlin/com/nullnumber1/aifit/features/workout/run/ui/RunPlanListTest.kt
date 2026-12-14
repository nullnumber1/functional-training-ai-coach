package com.nullnumber1.aifit.features.workout.run.ui

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.TextUnit
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.workout.R
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The run screen shows the plan only: segmented sets with dose chips, no fact cells and no
 * gestures.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunPlanListTest {
  @get:Rule val compose = createComposeRule()

  private val context: Context = ApplicationProvider.getApplicationContext()

  @Test
  fun `one segmented group per exercise with one segment per planned set`() {
    render()
    listOf(0, 1).forEach { item ->
      (0 until 3).forEach { set ->
        compose
          .onAllNodesWithTag("$RUN_PLAN_SET_TAG:$item:$set", useUnmergedTree = true)
          .assertCountEquals(1)
      }
    }
    compose.onAllNodesWithText("Set 1").assertCountEquals(2)
    compose.onAllNodesWithText("Set 3").assertCountEquals(2)
  }

  @Test
  fun `segments carry the dose and no fact or done column`() {
    render()
    compose.onAllNodesWithContentDescription("8 reps", useUnmergedTree = true).assertCountEquals(3)
    compose.onAllNodesWithContentDescription("60 kg", useUnmergedTree = true).assertCountEquals(3)
    compose.onAllNodesWithText(label(R.string.log_column_fact)).assertCountEquals(0)
    compose.onAllNodesWithText(label(R.string.log_column_done)).assertCountEquals(0)
    compose.onAllNodesWithText(label(R.string.log_unknown)).assertCountEquals(0)
  }

  /** Exercise names are list rows, so they use the documented titleMedium role (DESIGN.md). */
  @Test
  fun `exercise names use the list row style`() {
    var expected: TextUnit? = null
    compose.setContent {
      AppTheme {
        expected = MaterialTheme.typography.titleMedium.fontSize
        Surface { RunPlanList(items()) }
      }
    }
    compose.waitForIdle()
    val results = mutableListOf<TextLayoutResult>()
    val laidOut =
      compose
        .onNodeWithText("Back squat")
        .fetchSemanticsNode()
        .config[SemanticsActions.GetTextLayoutResult]
        .action
        ?.invoke(results)
    assertEquals(true, laidOut)
    assertEquals(checkNotNull(expected), results.single().layoutInput.style.fontSize)
  }

  /** A set is not a button: neither tap logging nor long-press editing is offered (F8). */
  @Test
  fun `a planned set has no click or long click action`() {
    render()
    val node =
      compose
        .onAllNodesWithTag("$RUN_PLAN_SET_TAG:0:0", useUnmergedTree = true)[0]
        .fetchSemanticsNode()
    assertFalse(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick).matches(node))
    assertFalse(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick).matches(node))
  }

  @Test fun lightGolden() = golden(ThemeMode.Light, "run_plan_list_light")

  @Test fun darkGolden() = golden(ThemeMode.Dark, "run_plan_list_dark")

  private fun golden(mode: ThemeMode, name: String) {
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) { Surface { RunPlanList(items()) } }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }

  private fun render() {
    compose.setContent { AppTheme { Surface { RunPlanList(items()) } } }
    compose.waitForIdle()
    compose.onNodeWithText("Back squat").assertIsDisplayed()
  }

  private fun items() = sampleBlock().items.map { it.copy(item = it.item.copy(restSec = 90)) }

  private fun label(resId: Int): String = context.getString(resId)
}
