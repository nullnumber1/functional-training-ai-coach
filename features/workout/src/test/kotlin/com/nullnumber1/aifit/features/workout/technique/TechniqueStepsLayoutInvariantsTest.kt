package com.nullnumber1.aifit.features.workout.technique

import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import com.nullnumber1.aifit.core.model.Source
import com.nullnumber1.aifit.core.model.TextMode
import com.nullnumber1.aifit.core.ui.modifier.LocalSheetBottomInset
import com.nullnumber1.aifit.core.ui.technique.TECHNIQUE_SCROLL_TAG
import com.nullnumber1.aifit.core.ui.technique.TechniqueSheetContent
import com.nullnumber1.aifit.core.ui.testing.LayoutMatrix
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Technique steps keep their text clear of clipping and mid-word breaks and the last element clear
 * of the navigation bar over the full font, locale and width matrix. The body uses the screenshot
 * fixture's long Russian name, steps and place, plus a three-digit dose, and is long enough to
 * scroll in every matrix case so the inset check is meaningful.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class TechniqueStepsLayoutInvariantsTest(
  fontScale: Float,
  localeTag: String,
  widthDp: Int,
) {
  private val matrix = LayoutMatrix(fontScale, localeTag, widthDp)

  @get:Rule val compose = createComposeRule()

  @Test
  fun stepsKeepLayoutInvariantsAtTheTop() {
    render()
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun stepsKeepLayoutInvariantsAtTheEndOfTheScroll() {
    render()
    val scroll = compose.onNodeWithTag(TECHNIQUE_SCROLL_TAG)
    scroll.performSemanticsAction(SemanticsActions.ScrollBy) { check(it(0f, FAR_PX)) }
    compose.waitForIdle()
    val range = scroll.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
    check(range.maxValue() > 0f) { "the steps must scroll for the inset check to be meaningful" }
    check(range.value() >= range.maxValue()) {
      "the steps must be at the end of the scroll: ${range.value()} of ${range.maxValue()}"
    }

    val root = compose.onRoot()
    val safeBottom =
      root.fetchSemanticsNode().boundsInRoot.bottom -
        with(compose.density) { BOTTOM_INSET_DP.dp.toPx() }
    compose.assertLayoutInvariants(root, sheetBottomPx = safeBottom)
  }

  private fun render() {
    compose.setContent {
      matrix.Content {
        AppTheme {
          CompositionLocalProvider(LocalSheetBottomInset provides BOTTOM_INSET_DP.dp) {
            Surface {
              TechniqueSheetContent(
                name = LONG_RU_NAME,
                images = listOf("missing.png"),
                instructions = STEPS,
                doseText = "312 kg",
                note = LONG_PLACE,
                onEdit = {},
                nameEnglish = LONG_EN_CAPTION,
                source =
                  Source(
                    title = LONG_RU_SOURCE,
                    url = "https://example.invalid/wiki",
                    license = "CC BY-SA 4.0",
                    mode = TextMode.CC_BY_SA,
                  ),
              )
            }
          }
        }
      }
    }
    compose.waitForIdle()
  }

  companion object {
    private const val BOTTOM_INSET_DP = 48
    private const val FAR_PX = 1_000_000f
    private const val LONG_RU_NAME =
      "Растяжка лёжа на животе с отведением согнутой ноги к противоположной руке"
    private const val LONG_EN_CAPTION =
      "Lying prone stretch with the bent leg pulled towards the opposite shoulder"
    private const val LONG_PLACE = "Физкультурно-оздоровительный комплекс Заречье"
    private const val LONG_RU_SOURCE = "Правила функционального многоборья"
    private const val LONG_STEP =
      "Встаньте прямо, ноги на ширине плеч и чуть согнуты в коленях, поясница слегка прогнута"

    // Enough long steps to scroll even at font scale 1.0 on the widest case.
    private val STEPS = List(16) { LONG_STEP }

    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{index}: {0}")
    fun configurations(): List<Array<Any>> = LayoutMatrix.cases()
  }
}
