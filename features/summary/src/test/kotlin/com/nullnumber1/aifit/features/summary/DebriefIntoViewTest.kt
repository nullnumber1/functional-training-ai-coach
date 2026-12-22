package com.nullnumber1.aifit.features.summary

import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ai.debrief.DebriefTurn
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** How Summary follows the phases of the debrief, in the cases with long or repeated content. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h914dp-xxhdpi")
class DebriefIntoViewTest {
  @get:Rule val compose = createComposeRule()

  private var phase by mutableStateOf<DebriefUiState>(DebriefUiState.Idle)

  @Test
  fun `the current question is in view when the earlier turns are taller than the window`() {
    render()
    val answer = "A long synthetic answer about the last set. ".repeat(30)

    change(
      DebriefUiState.Question(
        text = "And how heavy was the bar?",
        turns = List(3) { DebriefTurn("Question $it", answer) },
        answer = "",
        followUps = 3,
      ),
    )

    val viewport = bounds(SummaryTags.SCROLL)
    val question = bounds(SummaryTags.DEBRIEF_QUESTION_TEXT)
    val field = bounds(SummaryTags.DEBRIEF_QUESTION_ANSWER)
    assertTrue("question $question, visible part $viewport", question.top >= viewport.top - 1f)
    assertTrue("field $field, visible part $viewport", field.bottom <= viewport.bottom + 1f)
    assertTrue("the question is not visible: $question", question.height > 0f)
  }

  @Test
  fun `a phase that is there from the start does not move the screen`() {
    phase = SummaryLayoutFixtures.question()

    render()

    assertEquals(0f, position(), 1f)
  }

  @Test
  fun `the live region exists before the question and speaks each phase once`() {
    render()
    val idle = liveRegion()
    assertEquals(null, idle.spoken())

    change(SummaryLayoutFixtures.failed())
    val failed = liveRegion()
    assertEquals("a new node is not announced", idle.id, failed.id)
    assertTrue("the error is not spoken", !failed.spoken().isNullOrBlank())

    // A silent phase in between makes the same error a change again.
    change(DebriefUiState.Working)
    assertEquals(null, liveRegion().spoken())
    change(SummaryLayoutFixtures.failed())
    assertEquals(failed.spoken(), liveRegion().spoken())
  }

  @Test
  fun `the same phase scrolls again after another one`() {
    render()
    change(DebriefUiState.Working)
    scrollToTop()
    change(SummaryLayoutFixtures.failed())
    scrollToTop()

    change(DebriefUiState.Working)

    assertTrue("the loading indicator stays out of view", position() > 0f)
  }

  private fun liveRegion() =
    compose
      .onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion), useUnmergedTree = true)
      .fetchSemanticsNode()

  private fun SemanticsNode.spoken(): String? =
    config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")

  private fun bounds(tag: String) =
    compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

  private fun position(): Float =
    compose
      .onNodeWithTag(SummaryTags.SCROLL, useUnmergedTree = true)
      .fetchSemanticsNode()
      .config[SemanticsProperties.VerticalScrollAxisRange]
      .value()

  private fun scrollToTop() {
    compose.onNodeWithTag(SummaryTags.SCROLL, useUnmergedTree = true).performSemanticsAction(
      SemanticsActions.ScrollBy,
    ) {
      it(0f, -SummaryLayoutFixtures.FAR_PX)
    }
    compose.waitForIdle()
    assertEquals(0f, position(), 1f)
  }

  private fun change(next: DebriefUiState) {
    compose.runOnIdle { phase = next }
    compose.waitForIdle()
  }

  private fun render() {
    compose.setContent {
      AppTheme {
        Surface {
          SummaryScreen(
            state =
              SummaryUiState(
                workoutTitle = "Synthetic session",
                blocks = List(8) { BlockSummary("Block", null, BlockKind.Strength) },
                effort = 7,
                howItWent = "Synthetic note.",
              ),
            onEffort = {},
            onBlockRating = { _, _ -> },
            onHowItWent = {},
            onDictate = {},
            onSave = {},
            debrief = phase,
          )
        }
      }
    }
    compose.waitForIdle()
  }
}
