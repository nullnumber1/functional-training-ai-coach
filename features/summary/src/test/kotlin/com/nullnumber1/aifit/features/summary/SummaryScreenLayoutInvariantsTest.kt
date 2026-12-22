package com.nullnumber1.aifit.features.summary

import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import com.nullnumber1.aifit.core.ui.component.BlockSummary as BlockSummaryKey
import com.nullnumber1.aifit.core.ui.testing.LayoutMatrix
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The filled and the default summary keep their layout invariants over the full font, locale and
 * width matrix. Both states come from the summary screenshot fixtures.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SummaryScreenLayoutInvariantsTest(
  fontScale: Float,
  localeTag: String,
  widthDp: Int,
) {
  private val matrix = LayoutMatrix(fontScale, localeTag, widthDp)

  @get:Rule val compose = createComposeRule()

  @Test
  fun filledSummary() {
    renderFilled()
    // Both block titles are summaries, so the invariants require them to open (#627).
    compose.onAllNodes(SemanticsMatcher.keyIsDefined(BlockSummaryKey)).assertCountEquals(2)
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun filledSummaryAtTheEndOfTheScroll() {
    renderFilled()
    scrollToEnd()
    compose.assertLayoutInvariants(compose.onRoot())
  }

  /** An AI title with a hyphenated Russian compound breaks after its hyphens, not inside a word. */
  @Test
  fun hyphenatedRussianTitle() {
    renderFilled(SummaryLayoutFixtures.filledSummary().copy(workoutTitle = HYPHENATED_RU_TITLE))
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun defaultSummary() {
    compose.setContent {
      matrix.Content { AppTheme { Surface { SummaryScreen() } } }
    }
    compose.waitForIdle()
    compose.assertLayoutInvariants(compose.onRoot())
  }

  private fun renderFilled(state: SummaryUiState = SummaryLayoutFixtures.filledSummary()) {
    compose.setContent {
      matrix.Content {
        AppTheme {
          Surface {
            SummaryScreen(
              state = state,
              onEffort = {},
              onBlockRating = { _, _ -> },
              onHowItWent = {},
              onDictate = {},
              onSave = {},
            )
          }
        }
      }
    }
    compose.waitForIdle()
  }

  private fun scrollToEnd() {
    compose.onNodeWithTag(SummaryTags.SCROLL).performSemanticsAction(SemanticsActions.ScrollBy) {
      check(it(0f, SummaryLayoutFixtures.FAR_PX))
    }
    compose.waitForIdle()
  }

  companion object {
    /** The Pixel 7 report title (#525): at fontScale 1 its last part split inside the word. */
    const val HYPHENATED_RU_TITLE = "Приседания, жим стоя и связка гребля-махи-подтягивания"

    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{index}: {0}")
    fun configurations(): List<Array<Any>> = LayoutMatrix.cases()
  }
}
