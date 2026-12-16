package com.nullnumber1.aifit.features.history.detail

import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import com.nullnumber1.aifit.core.ui.testing.LayoutMatrix
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The detail header must keep its layout invariants across the worst font, locale and width mix.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class HistoryDetailLayoutInvariantsTest(
  fontScale: Float,
  localeTag: String,
  widthDp: Int,
) {
  private val matrix = LayoutMatrix(fontScale, localeTag, widthDp)

  @get:Rule val compose = createComposeRule()

  companion object {
    private const val DETAIL_FOOTER = "Heavy squats, finisher felt fast."
    private const val LONG_TITLE =
      "Upper body push and pull with a long interval finisher, mobility and an extended stretch"

    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{index}: {0}")
    fun configurations(): List<Array<Any>> = LayoutMatrix.cases()
  }

  @Test
  fun expandedHeader() {
    render()
    compose.assertLayoutInvariants(compose.onNodeWithTag(DETAIL_TOP_BAR_TAG))
  }

  @Test
  fun collapsedHeader() {
    render()
    compose.onNodeWithText(DETAIL_FOOTER).performScrollTo()
    compose.waitForIdle()
    compose.onNodeWithTag(DETAIL_TITLE_COLLAPSED).assertExists()
    compose.assertLayoutInvariants(compose.onNodeWithTag(DETAIL_TOP_BAR_TAG))
  }

  /**
   * A title that cannot fit proves the faded-overflow marking, not a short sample, keeps it green.
   */
  @Test
  fun collapsedLongTitle() {
    render(sampleDetailContent.copy(title = LONG_TITLE))
    compose.onNodeWithText(DETAIL_FOOTER).performScrollTo()
    compose.waitForIdle()
    val title = compose.onNodeWithTag(DETAIL_TITLE_COLLAPSED, useUnmergedTree = true)
    val layouts = mutableListOf<TextLayoutResult>()
    val getLayout = title.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult]
    check(getLayout.action!!.invoke(layouts))
    check(layouts.single().hasVisualOverflow) { "the long title must overflow the collapsed bar" }
    compose.assertLayoutInvariants(compose.onNodeWithTag(DETAIL_TOP_BAR_TAG))
  }

  private fun render(content: HistoryDetailUiState.Content = sampleDetailContent) {
    compose.setContent {
      matrix.Content { AppTheme { Surface { HistoryDetailScreen(content, onBack = {}) } } }
    }
    compose.waitForIdle()
  }
}
