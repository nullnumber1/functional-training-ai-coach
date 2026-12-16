package com.nullnumber1.aifit.core.ui.technique

import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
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

    private const val BOTTOM_INSET_DP = 24
    private val STEPS = listOf("Brace your core before the descent.", "Descend below parallel.")
  }

  @Test
  fun bodyKeepsLayoutInvariants() {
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
    compose.onNodeWithText(STEPS.last()).performScrollTo()
    compose.waitForIdle()
    val root = compose.onRoot()
    val safeBottom =
      root.fetchSemanticsNode().boundsInRoot.bottom -
        with(compose.density) { BOTTOM_INSET_DP.dp.toPx() }
    compose.assertLayoutInvariants(root, sheetBottomPx = safeBottom)
  }
}
