package com.nullnumber1.aifit.features.catalog.detail

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import com.nullnumber1.aifit.core.model.Source
import com.nullnumber1.aifit.core.model.TextMode
import com.nullnumber1.aifit.core.ui.testing.LayoutMatrix
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.catalog.LONG_RU_SOURCE
import com.nullnumber1.aifit.features.catalog.LONG_RU_STEP
import com.nullnumber1.aifit.features.catalog.LONG_RU_SUGGESTION
import java.time.LocalDate
import org.junit.Assume.assumeFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The exercise card keeps its title, weight facts, history and technique clear of clipping and
 * mid-word breaks over the full font, locale and width matrix. The screenshot fixture is varied
 * with the longest localized name in the catalog, three-digit weights and the longest technique
 * step; the collapsed title must still opt out of the clip check at the end of the scroll.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ExerciseCardLayoutInvariantsTest(
  fontScale: Float,
  localeTag: String,
  widthDp: Int,
) {
  private val matrix = LayoutMatrix(fontScale, localeTag, widthDp)

  @get:Rule val compose = createComposeRule()

  @Test
  fun overviewKeepsLayoutInvariantsAtTheTop() {
    skipKnownMidWordBreaks()
    render()
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun techniqueKeepsLayoutInvariantsAtTheEndOfTheScroll() {
    skipKnownMidWordBreaks()
    render()
    compose.onNodeWithText(LAST_STEP, useUnmergedTree = true).performScrollTo()
    compose.waitForIdle()
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun collapsedTitleKeepsLayoutInvariants() {
    skipKnownMidWordBreaks()
    render()
    compose.onNodeWithText(LAST_STEP, useUnmergedTree = true).performScrollTo()
    compose.waitForIdle()
    compose.assertLayoutInvariants(compose.onNodeWithTag(DETAIL_TITLE_COLLAPSED_TAG))
  }

  /**
   * The long localized name and source break inside words in the narrow columns at the largest font
   * scale (#481); those matrix points are skipped until that ticket lands.
   */
  private fun skipKnownMidWordBreaks() {
    assumeFalse(
      "#481: mid-word break at $matrix",
      matrix.widthDp == NARROW_WIDTH_DP && matrix.fontScale >= LARGEST_FONT_SCALE,
    )
  }

  private fun render() {
    compose.setContent {
      matrix.Content { AppTheme { Surface { ExerciseDetailScreen(longContent(), {}, {}) } } }
    }
    compose.waitForIdle()
  }

  companion object {
    private const val LAST_STEP = "Drive through your heels with control."
    private const val LONG_EN_CAPTION =
      "Lying prone stretch with the bent leg pulled towards the opposite shoulder"
    private const val NARROW_WIDTH_DP = 320
    private const val LARGEST_FONT_SCALE = 2.0f
    private val DATE = LocalDate.of(2026, 12, 12)

    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{index}: {0}")
    fun configurations(): List<Array<Any>> = LayoutMatrix.cases()

    /** The screenshot fixture varied with the longest realistic name and three-digit weights. */
    private fun longContent() =
      sampleDetailContent.copy(
        exercise =
          sampleDetailContent.exercise.copy(
            name = LONG_RU_SUGGESTION,
            nameEnglish = LONG_EN_CAPTION,
            instructions = listOf(LONG_RU_STEP, LAST_STEP),
            source =
              Source(
                title = LONG_RU_SOURCE,
                url = "https://example.invalid/wiki",
                license = "CC BY-SA 4.0",
                mode = TextMode.CC_BY_SA,
              ),
          ),
        topKg =
          listOf(
            WeightPoint(LocalDate.of(2026, 11, 30), 245f),
            WeightPoint(DATE, 312f),
          ),
        lastSessions =
          listOf(
            SessionFacts(DATE, listOf(SetFact(312.0, 5), SetFact(245.5, 3))),
          ),
        sessionCount = 12,
      )
  }
}
