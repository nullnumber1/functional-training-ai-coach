package com.nullnumber1.aifit.features.summary

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.ui.R as CoreR
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.label.runTimeLabel
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * In the plan-versus-actual table the first plan value and the first actual value of a set share
 * one baseline, whether the actual value sits in the editable weight field or is a plain text.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ReviewTableBaselineTest {
  @get:Rule val compose = createComposeRule()

  @Test fun `plan and actual share the first baseline at font scale 1`() = assertSharedBaselines()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `plan and actual share the first baseline at font scale 2 in Russian`() =
    assertSharedBaselines()

  private fun assertSharedBaselines() {
    render()
    val context = ApplicationProvider.getApplicationContext<Context>()

    // Weighted set row: the plan weight against the value inside the editable kg field.
    val planKg =
      context.getString(
        CoreR.string.value_with_unit,
        "80",
        context.getString(CoreR.string.dose_unit_kg),
      )
    // A text field exposes its semantics on the decoration and on the inner input; the inner one
    // is the smallest node and its bounds are the bounds of the value text itself.
    val fieldValue =
      compose
        .onAllNodes(
          hasSetTextAction() and hasAnyAncestor(hasTestTag(KG_TAG)),
          useUnmergedTree = true,
        )
        .fetchSemanticsNodes()
        .filter { it.config.getOrNull(SemanticsActions.GetTextLayoutResult) != null }
        .minByOrNull { it.boundsInRoot.height }
    checkNotNull(fieldValue) { "no editable value node inside $KG_TAG" }
    assertOneBaseline(planKg, fieldValue)

    // Read-only row: both values are plain text lines.
    val valuePattern = context.getString(CoreR.string.value_with_unit)
    val hours = context.getString(CoreR.string.dose_unit_hours)
    val minutes = context.getString(CoreR.string.dose_unit_minutes)
    val seconds = context.getString(CoreR.string.dose_unit_seconds)
    val planTime = runTimeLabel(615, hours, minutes, seconds, valuePattern)
    val actualTime = runTimeLabel(75, hours, minutes, seconds, valuePattern)
    assertOneBaseline(
      planTime,
      compose.onNodeWithText(actualTime, useUnmergedTree = true).fetchSemanticsNode(),
    )
  }

  private fun assertOneBaseline(planText: String, actual: SemanticsNode) {
    val plan = compose.onNodeWithText(planText, useUnmergedTree = true).fetchSemanticsNode()
    val planBaseline = baselineOf(plan)
    val actualBaseline = baselineOf(actual)
    val oneDp =
      ApplicationProvider.getApplicationContext<Context>().resources.displayMetrics.density
    assertTrue(
      "plan '$planText' baseline $planBaseline differs from actual $actualBaseline by more than 1 dp",
      abs(planBaseline - actualBaseline) <= oneDp,
    )
  }

  /** The first baseline of a text node in root coordinates. */
  private fun baselineOf(node: SemanticsNode): Float {
    val layouts = mutableListOf<TextLayoutResult>()
    val action =
      checkNotNull(node.config[SemanticsActions.GetTextLayoutResult].action) {
        "no text layout result on ${node.config}"
      }
    check(action(layouts)) { "the node did not report its text layout" }
    return node.boundsInRoot.top + layouts.single().getFirstBaseline(0)
  }

  private fun render() {
    val phase =
      DebriefUiState.Review(
        listOf(
          ReviewRow(
            key = "s:0:0:0",
            title = ReviewTitle.Text("Back squat"),
            plan = ReviewValues(kg = 80.0, reps = 8),
            actual = ReviewValues(kg = 62.5, reps = 6, done = true),
            editableKg = true,
          ),
          ReviewRow(
            key = "b:0",
            title = ReviewTitle.Text("AMRAP"),
            plan = ReviewValues(timeSec = 615),
            actual = ReviewValues(timeSec = 75, done = true),
            editor = ReviewEditorKind.Metcon,
            format = BlockFormat.Amrap,
          ),
        ),
      )
    compose.setContent {
      AppTheme {
        Surface {
          DebriefSection(
            phase = phase,
            callbacks = DebriefCallbacks({}, {}, {}, {}, { _, _ -> }, { _, _ -> }, {}, {}, {}, {}),
            dictationButton = DictationButtonState.Idle,
            modelDownloadMb = null,
          )
        }
      }
    }
    compose.waitForIdle()
  }

  private companion object {
    const val KG_TAG = "summary-review-kg-s:0:0:0"
  }
}
