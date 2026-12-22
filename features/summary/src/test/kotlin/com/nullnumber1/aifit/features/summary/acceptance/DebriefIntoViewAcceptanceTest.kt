package com.nullnumber1.aifit.features.summary.acceptance

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ai.debrief.DebriefTurn
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.summary.BlockSummary
import com.nullnumber1.aifit.features.summary.DebriefUiState
import com.nullnumber1.aifit.features.summary.R
import com.nullnumber1.aifit.features.summary.SummaryLayoutFixtures
import com.nullnumber1.aifit.features.summary.SummaryScreen
import com.nullnumber1.aifit.features.summary.SummaryTags
import com.nullnumber1.aifit.features.summary.SummaryUiState
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val EN_WINDOW = "en-w411dp-h914dp-xxhdpi"
private const val RU_WINDOW = "ru-w411dp-h914dp-xxhdpi"

/** A position between the top and the debrief, where the user reads the blocks. */
private const val READING_PX = 300f

private val firstQuestion =
  DebriefUiState.Question(
    text = "How many reps did you do in the last set?",
    turns = emptyList(),
    answer = "",
    followUps = 1,
  )

private val secondQuestion =
  DebriefUiState.Question(
    text = "And how heavy was the bar?",
    turns = listOf(DebriefTurn(firstQuestion.text, "Eight, the last one was slow.")),
    answer = "",
    followUps = 2,
  )

/**
 * Acceptance tests of #664 on the screen itself: a new phase of the debrief or a new question is
 * brought into view, and nothing else moves the scroll.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = EN_WINDOW)
class DebriefIntoViewAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private var summary by
    mutableStateOf(
      SummaryUiState(
        workoutTitle = "Synthetic session",
        blocks = List(LONG_SUMMARY_BLOCKS) { BlockSummary("Block", null, BlockKind.Strength) },
        effort = 7,
        howItWent = "Synthetic note.",
      ),
    )
  private var phase by mutableStateOf<DebriefUiState>(DebriefUiState.Idle)

  @Test fun `loading comes into view in English`() = checkLoading()

  @Test
  @Config(qualifiers = RU_WINDOW, fontScale = 2f)
  fun `loading comes into view in Russian at font scale two`() = checkLoading()

  @Test fun `the question and its answer field come into view in English`() = checkQuestion()

  @Test
  @Config(qualifiers = RU_WINDOW, fontScale = 2f)
  fun `the question and its answer field come into view in Russian at font scale two`() =
    checkQuestion()

  @Test fun `the start of the review comes into view in English`() = checkReview()

  @Test
  @Config(qualifiers = RU_WINDOW, fontScale = 2f)
  fun `the start of the review comes into view in Russian at font scale two`() = checkReview()

  @Test fun `the error and Retry come into view in English`() = checkError()

  @Test
  @Config(qualifiers = RU_WINDOW, fontScale = 2f)
  fun `the error and Retry come into view in Russian at font scale two`() = checkError()

  @Test
  fun `the second question comes into view when it replaces the first one`() {
    showAtTop()
    change { phase = firstQuestion }
    compose.scrollSummaryTo(0f)

    change { phase = secondQuestion }

    assertQuestionInView()
  }

  @Test
  fun `TalkBack announces the question and then the next one`() {
    showAtTop()

    change { phase = firstQuestion }
    assertAnnounced(firstQuestion.text)

    change { phase = secondQuestion }
    assertAnnounced(secondQuestion.text)
  }

  @Test
  fun `TalkBack announces the error`() {
    showAtTop()

    change { phase = SummaryLayoutFixtures.failed() }

    assertAnnounced(text(R.string.summary_debrief_error_title))
  }

  @Test
  fun `an answer that is being typed does not move the screen`() {
    showAtTop()
    change { phase = firstQuestion }
    compose.scrollSummaryTo(READING_PX)

    change { phase = firstQuestion.copy(answer = "E") }
    change { phase = firstQuestion.copy(answer = "Eight") }

    assertPosition(READING_PX)
  }

  @Test
  fun `an edited note does not move the screen while the question waits`() {
    showAtTop()
    change { phase = firstQuestion }
    compose.scrollSummaryTo(READING_PX)

    change { summary = summary.copy(howItWent = "Synthetic note!") }

    assertPosition(READING_PX)
  }

  @Test
  fun `an edited value does not move the review`() {
    showAtTop()
    val review = SummaryLayoutFixtures.review()
    change { phase = review }
    compose.scrollSummaryTo(READING_PX)

    val rows = review.rows.map { it.copy(actual = it.actual?.copy(reps = 5)) }
    assertTrue(rows != review.rows, "the edit changes nothing")
    change { phase = DebriefUiState.Review(rows) }

    assertPosition(READING_PX)
  }

  @Test
  fun `Summary shown again with the same question keeps the place where the user reads`() {
    var visible by mutableStateOf(true)
    compose.setContent {
      val holder = rememberSaveableStateHolder()
      if (visible) holder.SaveableStateProvider("summary") { Content() }
    }
    change { phase = firstQuestion }
    compose.scrollSummaryTo(READING_PX)

    change { visible = false }
    compose.onNodeWithTag(SummaryTags.SCROLL).assertDoesNotExist()
    change { visible = true }

    assertPosition(READING_PX)
    assertQuestionReachable()
  }

  @Test
  fun `a restored screen keeps its scroll position and the question stays reachable`() {
    val restoration = StateRestorationTester(compose)
    restoration.setContent { Content() }
    change { phase = firstQuestion }
    compose.scrollSummaryTo(READING_PX)

    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()

    assertPosition(READING_PX)
    assertQuestionReachable()
  }

  private fun checkLoading() {
    showAtTop()

    change { phase = DebriefUiState.Working }

    compose.assertInView("the loading indicator", compose.loadingIndicator())
  }

  private fun checkQuestion() {
    showAtTop()

    change { phase = firstQuestion }

    assertQuestionInView()
  }

  private fun checkReview() {
    showAtTop()

    change { phase = SummaryLayoutFixtures.review() }

    val header = compose.onNodeWithText(text(R.string.summary_debrief_plan), useUnmergedTree = true)
    compose.assertInView("the review header", header)
  }

  private fun checkError() {
    showAtTop()

    change { phase = SummaryLayoutFixtures.failed() }

    val title = text(R.string.summary_debrief_error_title)
    compose.assertInView("the error", compose.onNodeWithText(title, useUnmergedTree = true))
    compose.assertInView("Retry", compose.onNodeWithTag(SummaryTags.DEBRIEF_ERROR_RETRY))
  }

  private fun assertQuestionInView() {
    val question = compose.onNodeWithTag(SummaryTags.DEBRIEF_QUESTION_TEXT, useUnmergedTree = true)
    compose.assertInView("the question", question)
    compose.assertInView(
      "the answer field",
      compose.onNodeWithTag(SummaryTags.DEBRIEF_QUESTION_ANSWER),
    )
  }

  private fun assertQuestionReachable() {
    val question = compose.onNodeWithTag(SummaryTags.DEBRIEF_QUESTION_TEXT, useUnmergedTree = true)
    compose.assertInView("the question", question.performScrollTo())
  }

  /** The scroll counts whole pixels, so a stay in place may differ by the rounding. */
  private fun assertPosition(expected: Float) {
    assertEquals(expected, compose.scrollPosition(), absoluteTolerance = 1f)
  }

  private fun assertAnnounced(text: String) {
    compose.assertAnnounced(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode(), text)
  }

  /** Shows Summary before Continue; the content above the debrief must not fit the window. */
  private fun showAtTop() {
    compose.setContent { Content() }
    compose.waitForIdle()
    val scroll = compose.onNodeWithTag(SummaryTags.SCROLL, useUnmergedTree = true)
    val range = scroll.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
    assertEquals(0f, range.value())
    assertTrue(range.maxValue() > READING_PX, "the synthetic Summary is too short")
  }

  private fun change(update: () -> Unit) {
    compose.runOnIdle(update)
    compose.waitForIdle()
  }

  private fun text(@StringRes id: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id)

  @Composable
  private fun Content() {
    AppTheme {
      Surface {
        SummaryScreen(
          state = summary,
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
}
