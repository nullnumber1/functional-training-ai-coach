package com.nullnumber1.aifit.features.workout.technique

import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import com.nullnumber1.aifit.core.model.Source
import com.nullnumber1.aifit.core.model.TextMode
import com.nullnumber1.aifit.core.ui.technique.TECHNIQUE_SCROLL_TAG
import com.nullnumber1.aifit.core.ui.technique.TechniqueSheetContent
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
 * Technique steps keep their text clear of clipping and mid-word breaks over the full font, locale
 * and width matrix. The body uses the screenshot fixture's long localized name, steps and place,
 * plus a three-digit dose, and is long enough to scroll in every matrix case.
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
    skipKnownCompoundBreak()
    render(note = LONG_PLACE)
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun stepsKeepLayoutInvariantsAtTheEndOfTheScroll() {
    skipKnownCompoundBreak()
    render(note = LONG_PLACE)
    scrollToEndAndAssertSheetBottom()
  }

  @Test
  fun attributionKeepsLayoutInvariants() {
    render(note = null)
    compose.assertLayoutInvariants(compose.onRoot())
    scrollToEndAndAssertSheetBottom()
  }

  private fun scrollToEndAndAssertSheetBottom() {
    val scroll = compose.onNodeWithTag(TECHNIQUE_SCROLL_TAG)
    scroll.performSemanticsAction(SemanticsActions.ScrollBy) { check(it(0f, FAR_PX)) }
    compose.waitForIdle()
    val range = scroll.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
    check(range.maxValue() > 0f) { "the sheet body must scroll to check its bottom edge" }
    check(range.value() >= range.maxValue()) {
      "the sheet body must be at the end of its scroll: ${range.value()} of ${range.maxValue()}"
    }
    val root = compose.onRoot()
    val sheetBottomPx = root.fetchSemanticsNode().boundsInRoot.bottom
    compose.assertLayoutInvariants(root, sheetBottomPx = sheetBottomPx)
  }

  /**
   * Minikin does not break after the hyphen in 'Физкультурно-оздоровительный' (#481), so even in a
   * full-width body that compound word breaks mid-word at 18 exact matrix points: 320 dp at font
   * 1.3/1.5/1.75/2.0 (indices 6, 8, 10, 12, 14, 16, 18, 20, 22, 24, 26, 28) and 412 dp at font
   * 1.75/2.0 (indices 19, 21, 23, 25, 27, 29). Every other matrix point stays guarded.
   */
  private fun skipKnownCompoundBreak() {
    assumeFalse(
      "#481: hyphenated compound place name breaks mid-word at $matrix",
      (matrix.widthDp == NARROW_WIDTH_DP && matrix.fontScale >= NARROW_COMPOUND_FONT_SCALE) ||
        matrix.fontScale >= WIDE_COMPOUND_FONT_SCALE,
    )
  }

  private fun render(note: String?) {
    compose.setContent {
      matrix.Content {
        AppTheme {
          Surface {
            TechniqueSheetContent(
              name = EXERCISE_NAME,
              images = listOf("missing.png"),
              instructions = STEPS,
              doseText = "312 kg",
              note = note,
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
    compose.waitForIdle()
  }

  companion object {
    private const val FAR_PX = 1_000_000f
    private const val EXERCISE_NAME =
      "Растяжка лёжа на животе с отведением согнутой ноги к противоположной руке"
    private const val LONG_EN_CAPTION = "Lying prone stretch with the bent leg pulled back"
    private const val LONG_PLACE = "Физкультурно-оздоровительный комплекс Заречье"
    private const val LONG_RU_SOURCE = "Правила функционального многоборья"
    private const val LONG_STEP =
      "Встаньте прямо, ноги на ширине плеч и чуть согнуты в коленях, поясница слегка прогнута"
    private const val NARROW_WIDTH_DP = 320
    private const val NARROW_COMPOUND_FONT_SCALE = 1.3f
    private const val WIDE_COMPOUND_FONT_SCALE = 1.75f

    // Enough long steps to scroll even at font scale 1.0 on the widest case.
    private val STEPS = List(16) { LONG_STEP }

    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{index}: {0}")
    fun configurations(): List<Array<Any>> = LayoutMatrix.cases()
  }
}
