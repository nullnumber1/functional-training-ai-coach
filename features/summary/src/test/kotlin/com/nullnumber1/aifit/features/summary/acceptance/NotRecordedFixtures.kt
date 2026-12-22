package com.nullnumber1.aifit.features.summary.acceptance

import androidx.activity.findViewTreeOnBackPressedDispatcherOwner
import androidx.compose.material3.Surface
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import com.nullnumber1.aifit.core.model.history.DebriefFacts
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.summary.DebriefUiState
import com.nullnumber1.aifit.features.summary.ReviewEditors
import com.nullnumber1.aifit.features.summary.SummaryReducer.Event
import com.nullnumber1.aifit.features.summary.SummaryTags
import com.nullnumber1.aifit.features.summary.vm.SummaryRoute
import com.nullnumber1.aifit.features.summary.vm.SummaryVmUiState
import kotlin.test.assertEquals
import kotlin.test.assertIs
import org.robolectric.shadows.ShadowDialog

/** A run fact that names the run but has neither its distance nor its time. */
internal const val RUN_WITHOUT_VALUES =
  """{"sets":[],"blocks":[],"runs":[{"blockIndex":0,"itemIndex":0}],"missing":[],"question":null}"""

/** The same run fact with an open question about both values. */
internal const val RUN_WITHOUT_VALUES_ASKED =
  """{"sets":[],"blocks":[],"runs":[{"blockIndex":0,"itemIndex":0}],"missing":[{"blockIndex":0,"itemIndex":0,"field":"distanceM"},{"blockIndex":0,"itemIndex":0,"field":"timeSec"}],"question":"How far did you run?"}"""

internal const val RUN_WITH_DISTANCE_ONLY =
  """{"sets":[],"blocks":[],"runs":[{"blockIndex":0,"itemIndex":0,"distanceM":5000.0}],"missing":[],"question":null}"""

internal const val SKIPPED_RUN =
  """{"sets":[{"blockIndex":0,"itemIndex":0,"setIndex":0,"done":false}],"blocks":[],"runs":[],"missing":[],"question":null}"""

/**
 * Facts of the shared editor plan without a single value: a done set, a run, a block for time and
 * an AMRAP.
 */
internal const val EVERY_FACT_WITHOUT_VALUES =
  """{"sets":[{"blockIndex":0,"itemIndex":0,"setIndex":0,"done":true}],"blocks":[{"blockIndex":2,"cappedOut":false},{"blockIndex":3}],"runs":[{"blockIndex":1,"itemIndex":0}],"missing":[],"question":null}"""

/** A skipped set and a capped block; the other rows of the editor plan have no fact. */
internal const val SKIPPED_SET_AND_CAPPED_BLOCK =
  """{"sets":[{"blockIndex":0,"itemIndex":0,"setIndex":0,"done":false}],"blocks":[{"blockIndex":2,"cappedOut":true}],"runs":[],"missing":[],"question":null}"""

/** Texts of one review row, from top to bottom. */
internal data class ReviewCells(val plan: List<String>, val actual: List<String>)

/** The connected review as the user sees it: rows are read and tapped on the screen. */
internal class ReviewOnScreen(private val compose: ComposeContentTestRule) {

  fun open(debrief: EditorDebrief) {
    compose.setContent { AppTheme { Surface { SummaryRoute(debrief.viewModel, onDone = {}) } } }
    compose.waitForIdle()
    compose.runOnIdle { debrief.review() }
    compose.waitForIdle()
    val asked = debrief.phase is DebriefUiState.Question
    if (asked) {
      compose.runOnIdle { debrief.viewModel.onEvent(Event.Enough) }
      compose.waitForIdle()
    }
    assertIs<DebriefUiState.Review>(debrief.phase, "setup: the review is not shown")
  }

  /** The plan is the left half of the row, the result is the right one. */
  fun cells(row: String): ReviewCells {
    val bounds = compose.onNodeWithTag(rowTag(row)).performScrollTo().fetchSemanticsNode()
    val middle = bounds.boundsInRoot.center.x
    val texts =
      compose
        .onAllNodes(
          SemanticsMatcher.keyIsDefined(SemanticsProperties.Text) and
            hasAnyAncestor(hasTestTag(rowTag(row))),
          useUnmergedTree = true,
        )
        .fetchSemanticsNodes()
        .sortedBy { it.boundsInRoot.top }
    val (plan, actual) = texts.partition { it.boundsInRoot.center.x < middle }
    return ReviewCells(
      plan.map { node -> node.config[SemanticsProperties.Text].joinToString("") { it.text } },
      actual.map { node -> node.config[SemanticsProperties.Text].joinToString("") { it.text } },
    )
  }

  /** Taps the plan side of the row: the other side of a set has a weight field of its own. */
  fun openEditor(row: String) {
    compose.onNodeWithTag(rowTag(row)).performScrollTo().performTouchInput {
      click(Offset(width / 4f, centerY))
    }
    compose.waitForIdle()
    assertEditors(1)
  }

  fun type(field: String, text: String) {
    compose.onNodeWithTag(field).performScrollTo().performTextReplacement(text)
    compose.waitForIdle()
  }

  fun saveEditor() {
    compose.onNodeWithTag(ReviewEditors.SAVE).performScrollTo().performClick()
    compose.waitForIdle()
    assertEditors(0)
  }

  fun assertEditors(count: Int) {
    compose.onAllNodesWithTag(ReviewEditors.SAVE).assertCountEquals(count)
  }

  fun leaveEditor() {
    val dialog = checkNotNull(ShadowDialog.getLatestDialog()) { "setup: no editor is shown" }
    val owner =
      checkNotNull(dialog.window?.decorView?.findViewTreeOnBackPressedDispatcherOwner()) {
        "setup: the editor has no back dispatcher"
      }
    owner.onBackPressedDispatcher.onBackPressed()
    compose.waitForIdle()
    assertEditors(0)
  }

  fun tapRowTwice(row: String) = tapTwice(rowTag(row))

  /** Both taps land before the screen can react to the first one. */
  fun tapTwice(tag: String) {
    val node = compose.onNodeWithTag(tag).performScrollTo().fetchSemanticsNode()
    val tap = checkNotNull(node.config[SemanticsActions.OnClick].action)
    compose.runOnUiThread { listOf(tap(), tap()) }
    compose.waitForIdle()
  }

  /** Saves the whole review and returns the facts that reached the storage. */
  fun save(debrief: EditorDebrief): DebriefFacts {
    compose.onNodeWithTag(SummaryTags.PINNED).performClick()
    compose.waitForIdle()
    assertEquals(1, debrief.stored.size, "saved reviews")
    return debrief.stored.first()
  }

  private fun rowTag(row: String) = "summary-review-row-$row"

  private val EditorDebrief.phase: DebriefUiState?
    get() = (viewModel.state.value as? SummaryVmUiState.Ready)?.summary?.debrief
}
