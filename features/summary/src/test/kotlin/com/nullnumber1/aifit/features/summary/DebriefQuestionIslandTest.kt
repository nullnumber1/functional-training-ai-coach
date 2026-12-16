package com.nullnumber1.aifit.features.summary

import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ai.debrief.DebriefTurn
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The debrief follow-up is one anchored island at the narrowest phone width and double font. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
class DebriefQuestionIslandTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `question field actions and earlier turns share one anchored island`() {
    showQuestion()
    assertAnchoredIsland()
    assertTurnsPrecedeQuestion()
    assertHeadingAndTouchTargets()
  }

  private fun showQuestion() {
    compose.setContent {
      AppTheme {
        Surface {
          DebriefSection(
            phase =
              DebriefUiState.Question(
                "Какой вес был в приседаниях?",
                listOf(DebriefTurn("Как прошло?", "Пять подходов.")),
                "",
                0,
              ),
            callbacks = DebriefCallbacks({}, {}, {}, {}, { _, _ -> }, { _, _ -> }, {}, {}, {}, {}),
            dictationButton = DictationButtonState.Idle,
            modelDownloadMb = null,
          )
        }
      }
    }
    compose.waitForIdle()
  }

  private fun assertAnchoredIsland() {
    compose
      .onNodeWithTag(SummaryTags.DEBRIEF_QUESTION_ISLAND, useUnmergedTree = true)
      .assertExists()
    listOf(
        SummaryTags.DEBRIEF_QUESTION_ANCHOR,
        SummaryTags.DEBRIEF_QUESTION_TEXT,
        SummaryTags.DEBRIEF_TURN_QUESTION,
        SummaryTags.DEBRIEF_TURN_ANSWER,
        SummaryTags.DEBRIEF_QUESTION_ANSWER,
        SummaryTags.DEBRIEF_QUESTION_SEND,
        SummaryTags.DEBRIEF_QUESTION_ENOUGH,
      )
      .forEach { tag ->
        compose
          .onNode(
            hasTestTag(tag) and inside(SummaryTags.DEBRIEF_QUESTION_ISLAND),
            useUnmergedTree = true,
          )
          .assertExists()
      }
    compose
      .onNode(
        hasTestTag(SummaryTags.DEBRIEF_QUESTION_SEND_ICON) and
          inside(SummaryTags.DEBRIEF_QUESTION_SEND),
        useUnmergedTree = true,
      )
      .assertExists()
  }

  /** The current question follows earlier turns and sits directly above its own answer field. */
  private fun assertTurnsPrecedeQuestion() {
    val turnQuestion = bounds(SummaryTags.DEBRIEF_TURN_QUESTION)
    val turnAnswer = bounds(SummaryTags.DEBRIEF_TURN_ANSWER)
    val question = bounds(SummaryTags.DEBRIEF_QUESTION_TEXT)
    val field = bounds(SummaryTags.DEBRIEF_QUESTION_ANSWER)
    assertTrue(
      "earlier turns must precede the current question: $turnAnswer, $question",
      turnQuestion.bottom <= question.top + 1f && turnAnswer.bottom <= question.top + 1f,
    )
    val gapPx = with(compose.density) { AppTheme.spacing.s.toPx() }
    assertTrue(
      "the answer field must follow the current question directly: $question, $field",
      field.top >= question.bottom - 1f && field.top - question.bottom <= gapPx * 2 + 2f,
    )
  }

  private fun bounds(tag: String) =
    compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

  private fun assertHeadingAndTouchTargets() {
    val question =
      compose
        .onNodeWithTag(SummaryTags.DEBRIEF_QUESTION_TEXT, useUnmergedTree = true)
        .fetchSemanticsNode()
    assertTrue(
      "the debrief question must keep heading semantics",
      question.config.getOrNull(SemanticsProperties.Heading) == Unit,
    )
    val minimumHeight = with(compose.density) { AppTheme.sizes.touchTarget.toPx() }
    listOf(SummaryTags.DEBRIEF_QUESTION_SEND, SummaryTags.DEBRIEF_QUESTION_ENOUGH).forEach { tag ->
      val button = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()
      assertTrue(
        "$tag is shorter than a touch target: ${button.boundsInRoot.height}",
        button.boundsInRoot.height >= minimumHeight - 1f,
      )
    }
  }

  /** Matches a node whose semantics ancestor carries [tag]. */
  private fun inside(tag: String) =
    SemanticsMatcher("inside $tag") { node ->
      var current = node.parent
      var found = false
      while (current != null && !found) {
        found = current.config.getOrNull(SemanticsProperties.TestTag) == tag
        current = current.parent
      }
      found
    }
}
