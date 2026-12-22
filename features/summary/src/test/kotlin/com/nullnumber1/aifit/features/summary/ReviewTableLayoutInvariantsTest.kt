package com.nullnumber1.aifit.features.summary

import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.testing.LayoutMatrix
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The plan-versus-actual table keeps its titles and value cells clear of clipping and mid-word
 * breaks over the full font, locale and width matrix. The state is the review screenshot fixture
 * with the longest catalog name and three-digit weights.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ReviewTableLayoutInvariantsTest(
  fontScale: Float,
  private val localeTag: String,
  widthDp: Int,
) {
  private val matrix = LayoutMatrix(fontScale, localeTag, widthDp)

  @get:Rule val compose = createComposeRule()

  @Test
  fun tableShowsTheLongestCatalogName() {
    render()
    compose.onNodeWithText(longestName(), useUnmergedTree = true).assertExists()
    compose.assertLayoutInvariants(compose.onRoot(), exerciseNames = setOf(longestName()))
  }

  @Test
  fun tableAtTheEndOfTheScroll() {
    render()
    compose.onNodeWithTag(SummaryTags.SCROLL).performSemanticsAction(SemanticsActions.ScrollBy) {
      check(it(0f, SummaryLayoutFixtures.FAR_PX))
    }
    compose.waitForIdle()
    compose.assertLayoutInvariants(compose.onRoot(), exerciseNames = setOf(longestName()))
  }

  private fun longestName(): String =
    if (localeTag == "ru") SummaryLayoutFixtures.LONGEST_RU_NAME
    else SummaryLayoutFixtures.LONGEST_EN_NAME

  private fun render() {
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
              debrief = SummaryLayoutFixtures.review(),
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
    private val noCallbacks =
      DebriefCallbacks({}, {}, {}, {}, { _, _ -> }, { _, _ -> }, {}, {}, {}, {})

    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{index}: {0}")
    fun configurations(): List<Array<Any>> = LayoutMatrix.cases()
  }
}
