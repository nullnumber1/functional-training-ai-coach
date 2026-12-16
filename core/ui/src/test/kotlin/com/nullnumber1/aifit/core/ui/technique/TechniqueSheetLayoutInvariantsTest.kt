package com.nullnumber1.aifit.core.ui.technique

import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import com.nullnumber1.aifit.core.ui.modifier.LocalSheetBottomInset
import com.nullnumber1.aifit.core.ui.testing.LayoutMatrix
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/** The sheet body keeps its last element clear of the navigation bar across the full matrix. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class TechniqueSheetLayoutInvariantsTest(
  fontScale: Float,
  localeTag: String,
  widthDp: Int,
) {
  private val matrix = LayoutMatrix(fontScale, localeTag, widthDp)

  @get:Rule val compose = createComposeRule()

  companion object {
    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{index}: {0}")
    fun configurations(): List<Array<Any>> = LayoutMatrix.cases()

    // Larger than the body's own vertical padding, so content that ignores the inset ends below
    // the safe line at the end of the scroll.
    private const val BOTTOM_INSET_DP = 48
    private const val FAR_PX = 1_000_000f

    // Enough steps to make the body scroll even at font scale 1.0 on the widest case.
    private val STEPS =
      List(24) { index ->
        "Step ${index + 1}: brace your core, keep the bar over mid-foot and control the descent."
      }
  }

  @Test
  fun bodyKeepsLayoutInvariantsAtTheEndOfTheScroll() {
    compose.setContent {
      matrix.Content {
        AppTheme {
          CompositionLocalProvider(LocalSheetBottomInset provides BOTTOM_INSET_DP.dp) {
            Surface { TechniqueSheetContent("Back squat", emptyList(), STEPS) }
          }
        }
      }
    }
    compose.waitForIdle()
    val scroll = compose.onNodeWithTag(TECHNIQUE_SCROLL_TAG)
    scroll.performSemanticsAction(SemanticsActions.ScrollBy) { check(it(0f, FAR_PX)) }
    compose.waitForIdle()
    val range = scroll.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
    check(range.maxValue() > 0f) { "the body must scroll for the inset check to be meaningful" }
    check(range.value() >= range.maxValue()) {
      "the body must be at the end of its scroll: ${range.value()} of ${range.maxValue()}"
    }

    val root = compose.onRoot()
    val safeBottom =
      root.fetchSemanticsNode().boundsInRoot.bottom -
        with(compose.density) { BOTTOM_INSET_DP.dp.toPx() }
    compose.assertLayoutInvariants(root, sheetBottomPx = safeBottom)
  }
}
