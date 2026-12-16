package com.nullnumber1.aifit.features.summary

import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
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
 * width matrix. The state is the screenshot fixture varied with a long note and a long place name.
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
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun filledSummaryAtTheEndOfTheScroll() {
    renderFilled()
    scrollToEnd()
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

  private fun renderFilled() {
    compose.setContent {
      matrix.Content {
        AppTheme {
          Surface {
            SummaryScreen(
              state = SummaryLayoutFixtures.filledSummary(),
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
    compose
      .onNodeWithTag(SummaryTags.SCROLL)
      .performSemanticsAction(SemanticsActions.ScrollBy) {
        check(it(0f, SummaryLayoutFixtures.FAR_PX))
      }
    compose.waitForIdle()
  }

  companion object {
    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{index}: {0}")
    fun configurations(): List<Array<Any>> = LayoutMatrix.cases()
  }
}
