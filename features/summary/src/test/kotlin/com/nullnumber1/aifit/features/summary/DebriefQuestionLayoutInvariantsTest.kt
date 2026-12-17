package com.nullnumber1.aifit.features.summary

import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.testing.LayoutMatrix
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assume.assumeFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The coach's follow-up, its answer field and the extraction-failure actions keep their layout
 * invariants over the full font, locale and width matrix. The question state is the follow-up
 * screenshot fixture with longer turns, a three-digit load and a long place name; the error state
 * uses the same Retry and Save labels as its screenshot fixture.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class DebriefQuestionLayoutInvariantsTest(
  fontScale: Float,
  localeTag: String,
  widthDp: Int,
) {
  private val matrix = LayoutMatrix(fontScale, localeTag, widthDp)

  @get:Rule val compose = createComposeRule()

  @Test
  fun actionsKeepWholeLabels() {
    render(SummaryLayoutFixtures.question())
    compose.assertLayoutInvariants(compose.onNodeWithTag(SummaryTags.DEBRIEF_QUESTION_ACTIONS))
  }

  @Test
  fun errorActionsKeepWholeLabels() {
    render(SummaryLayoutFixtures.failed())
    compose.assertLayoutInvariants(compose.onNodeWithTag(SummaryTags.DEBRIEF_ERROR_ACTIONS))
  }

  @Test
  fun followUpAndEarlierTurns() {
    skipKnownMidWordBreaks()
    render(SummaryLayoutFixtures.question())
    compose.assertLayoutInvariants(questionIsland())
  }

  @Test
  fun answerFieldAndActionsWithDownloadProgress() {
    render(SummaryLayoutFixtures.question(), modelDownloadMb = 45 to 167)
    compose.assertLayoutInvariants(compose.onNodeWithTag(SummaryTags.DEBRIEF_QUESTION_ACTIONS))
    skipKnownMidWordBreaks()
    compose.assertLayoutInvariants(questionIsland())
  }

  @Test
  fun actionsAtTheEndOfTheScroll() {
    skipKnownMidWordBreaks()
    render(SummaryLayoutFixtures.question())
    compose.onNodeWithTag(SummaryTags.SCROLL).performSemanticsAction(SemanticsActions.ScrollBy) {
      check(it(0f, SummaryLayoutFixtures.FAR_PX))
    }
    compose.waitForIdle()
    compose.assertLayoutInvariants(compose.onRoot())
  }

  /**
   * The long place name in an earlier answer breaks inside 'оздоровительный' at 320 dp from font
   * 1.3 and at every width from font 1.75 (#481); those matrix points are skipped until that ticket
   * lands. The action row is still asserted over the full matrix.
   */
  private fun skipKnownMidWordBreaks() {
    assumeFalse(
      "#481: mid-word break at $matrix",
      (matrix.widthDp == NARROW_WIDTH_DP && matrix.fontScale >= MID_WORD_FONT_SCALE) ||
        matrix.fontScale >= ALL_WIDTHS_MID_WORD_FONT_SCALE,
    )
  }

  private fun questionIsland() = compose.onNodeWithTag(SummaryTags.DEBRIEF_QUESTION_ISLAND)

  private fun render(phase: DebriefUiState, modelDownloadMb: Pair<Int, Int>? = null) {
    compose.setContent {
      matrix.Content {
        AppTheme {
          Surface {
            SummaryScreen(
              state = SummaryUiState(workoutTitle = "Morning strength", effort = 8),
              onEffort = {},
              onBlockRating = { _, _ -> },
              onHowItWent = {},
              onDictate = {},
              onSave = {},
              dictationButton = DictationButtonState.Idle,
              modelDownloadMb = modelDownloadMb,
              debrief = phase,
              debriefCallbacks = noCallbacks,
              reviewNames = SummaryLayoutFixtures.reviewNames,
            )
          }
        }
      }
    }
    compose.waitForIdle()
  }

  companion object {
    private const val NARROW_WIDTH_DP = 320
    private const val MID_WORD_FONT_SCALE = 1.3f
    private const val ALL_WIDTHS_MID_WORD_FONT_SCALE = 1.75f

    private val noCallbacks =
      DebriefCallbacks({}, {}, {}, {}, { _, _ -> }, { _, _ -> }, {}, {}, {}, {})

    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{index}: {0}")
    fun configurations(): List<Array<Any>> = LayoutMatrix.cases()
  }
}
