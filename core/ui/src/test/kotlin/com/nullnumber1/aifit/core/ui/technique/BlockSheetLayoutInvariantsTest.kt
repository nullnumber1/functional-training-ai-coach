package com.nullnumber1.aifit.core.ui.technique

import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.ui.modifier.LocalSheetBottomInset
import com.nullnumber1.aifit.core.ui.testing.LayoutMatrix
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/** Every exercise of the block sheet stays whole, tappable and clear of the navigation bar. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class BlockSheetLayoutInvariantsTest(
  fontScale: Float,
  localeTag: String,
  widthDp: Int,
) {
  private val matrix = LayoutMatrix(fontScale, localeTag, widthDp)

  @get:Rule val compose = createComposeRule()

  @Test
  fun topOfTheList() {
    render()
    compose.assertLayoutInvariants(compose.onRoot(), exerciseNames = setOf(LONGEST_RU_EXERCISE))
  }

  @Test
  fun endOfTheScroll() {
    render()
    compose.onNodeWithTag(BLOCK_SHEET_SCROLL_TAG).performSemanticsAction(
      SemanticsActions.ScrollBy,
    ) {
      check(it(0f, FAR_PX))
    }
    compose.waitForIdle()

    val root = compose.onRoot()
    val safeBottom =
      root.fetchSemanticsNode().boundsInRoot.bottom -
        with(compose.density) { BOTTOM_INSET_DP.dp.toPx() }
    compose.assertLayoutInvariants(
      root,
      sheetBottomPx = safeBottom,
      exerciseNames = setOf(LONGEST_RU_EXERCISE),
    )
  }

  private fun render() {
    val rows =
      Array(ROWS) { sheetExercise(LONGEST_RU_EXERCISE, sets = 10, load = Load(187.5, null, null)) }
    compose.setContent {
      matrix.Content {
        AppTheme {
          CompositionLocalProvider(LocalSheetBottomInset provides BOTTOM_INSET_DP.dp) {
            Surface { BlockSheetContent(sheetTarget(*rows), onExerciseClick = {}) }
          }
        }
      }
    }
    compose.waitForIdle()
  }

  companion object {
    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{index}: {0}")
    fun configurations(): List<Array<Any>> = LayoutMatrix.cases()

    private const val BOTTOM_INSET_DP = 48
    private const val FAR_PX = 1_000_000f

    // Enough rows to scroll even at font scale 1.0 on the widest case.
    private const val ROWS = 16
  }
}
