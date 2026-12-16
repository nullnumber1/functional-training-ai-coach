package com.nullnumber1.aifit.features.history.progress

import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import com.nullnumber1.aifit.core.ui.component.chart.ChartPoint
import com.nullnumber1.aifit.core.ui.component.chart.WeeklyBarChartTags
import com.nullnumber1.aifit.core.ui.testing.LayoutMatrix
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.PlaceLabel
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Progress charts and their captions keep clipped and mid-word text out of every island over the
 * full font, locale and width matrix, with the longest names, three-digit weights and long places.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ProgressLayoutInvariantsTest(
  fontScale: Float,
  localeTag: String,
  widthDp: Int,
) {
  private val matrix = LayoutMatrix(fontScale, localeTag, widthDp)

  @get:Rule val compose = createComposeRule()

  @Test
  fun chartsKeepLayoutInvariantsAtTheTop() {
    render()
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun chartsKeepLayoutInvariantsAtTheEndOfTheScroll() {
    render()
    scrollToEnd()
    compose.assertLayoutInvariants(compose.onRoot())
  }

  /** Canvas captions have no text semantics, so their exposed boxes are checked directly. */
  @Test
  fun axisCaptionsStayInsideTheChart() {
    render()
    compose.onNodeWithTag(WeeklyBarChartTags.CHART).performScrollTo()
    compose.waitForIdle()
    val chart = compose.onNodeWithTag(WeeklyBarChartTags.CHART).fetchSemanticsNode().boundsInRoot
    val captions =
      (0 until 12).mapNotNull { index ->
        compose
          .onAllNodesWithTag(WeeklyBarChartTags.axisCaption(index))
          .fetchSemanticsNodes()
          .singleOrNull()
          ?.boundsInRoot
      }
    check(captions.isNotEmpty()) { "the attendance chart must keep axis captions" }
    captions.forEach { bounds ->
      check(
        bounds.left >= chart.left - TOLERANCE &&
          bounds.right <= chart.right + TOLERANCE &&
          bounds.bottom <= chart.bottom + TOLERANCE,
      ) {
        "axis caption $bounds lies outside the chart $chart"
      }
    }
    compose.assertLayoutInvariants(compose.onRoot())
  }

  private fun render() {
    compose.setContent {
      matrix.Content { AppTheme { Surface { ProgressScreen(longProgress(), {}, {}) } } }
    }
    compose.waitForIdle()
  }

  private fun scrollToEnd() {
    compose.onNode(hasScrollAction()).performSemanticsAction(SemanticsActions.ScrollBy) { action ->
      check(action(0f, FAR_PX)) { "the progress content must scroll" }
    }
    compose.waitForIdle()
  }

  companion object {
    private const val LONG_PLACE = "Физкультурно-оздоровительный комплекс Заречье"
    private const val LONG_EXERCISE =
      "Растяжка лёжа на животе с отведением согнутой ноги к противоположной руке"
    private const val FAR_PX = 1_000_000f
    private const val TOLERANCE = 1f

    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{index}: {0}")
    fun configurations(): List<Array<Any>> = LayoutMatrix.cases()

    /** The screenshot fixtures with the longest names, three-digit weights and places. */
    private fun longProgress(): ProgressUiState.Content {
      val place = PlaceLabel.Named(LONG_PLACE)
      return sampleProgress.copy(
        attendanceByPlace =
          sampleProgress.attendanceByPlace.map { week ->
            week.copy(
              byPlace =
                week.byPlace.mapIndexed { index, part ->
                  if (index == 1) part.copy(place = place, key = place.key) else part
                },
            )
          },
        exercises =
          listOf(
            sampleProgress.exercises
              .first()
              .copy(
                name = LONG_EXERCISE,
                topKg =
                  listOf(
                    ChartPoint("Sep", 123f),
                    ChartPoint("Oct", 187.5f),
                    ChartPoint("Nov", 245f),
                    ChartPoint("Dec", 312f),
                  ),
                volumeKg =
                  listOf(
                    ChartPoint("Sep", 1_230f),
                    ChartPoint("Oct", 1_875f),
                    ChartPoint("Nov", 2_450f),
                    ChartPoint("Dec", 3_120f),
                  ),
              ),
          ),
        metcons = listOf(sampleProgress.metcons.first().copy(exercises = LONG_EXERCISE)),
        running =
          repeatedRunsProgress.running?.copy(
            repeated =
              listOf(
                repeatedRunsProgress.running!!
                  .repeated
                  .first()
                  .copy(
                    place = place,
                    points = listOf(ChartPoint("Nov", 3_600f), ChartPoint("Dec", 3_725f)),
                  ),
              ),
          ),
      )
    }
  }
}
