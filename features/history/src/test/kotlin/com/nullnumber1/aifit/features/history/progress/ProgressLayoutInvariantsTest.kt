package com.nullnumber1.aifit.features.history.progress

import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import com.nullnumber1.aifit.core.ui.component.chart.ChartPoint
import com.nullnumber1.aifit.core.ui.component.chart.WeeklyBarChartTags
import com.nullnumber1.aifit.core.ui.testing.LayoutMatrix
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.HistorySwitcherScreen
import com.nullnumber1.aifit.features.history.HistoryView
import com.nullnumber1.aifit.features.history.PlaceLabel
import com.nullnumber1.aifit.features.history.list.HistoryListUiState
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
    compose.assertLayoutInvariants(compose.onRoot(), exerciseNames = setOf(LONG_EXERCISE))
  }

  @Test
  fun chartsKeepLayoutInvariantsAtTheEndOfTheScroll() {
    render()
    scrollToEnd()
    compose.assertLayoutInvariants(compose.onRoot(), exerciseNames = setOf(LONG_EXERCISE))
  }

  /**
   * Canvas captions have no text semantics, so their exposed boxes are checked directly. The screen
   * has more than one weekly chart, so every chart is scrolled into view and checked against its
   * own captions.
   */
  @Test
  fun axisCaptionsStayInsideTheChart() {
    render()
    val chartCount =
      compose
        .onAllNodesWithTag(WeeklyBarChartTags.CHART, useUnmergedTree = true)
        .fetchSemanticsNodes()
        .size
    check(chartCount > 0) { "the progress screen must show a weekly chart" }
    repeat(chartCount) { index ->
      val chartNode =
        compose.onAllNodesWithTag(WeeklyBarChartTags.CHART, useUnmergedTree = true)[index]
      chartNode.performScrollTo()
      compose.waitForIdle()
      val chart = chartNode.fetchSemanticsNode()
      val captions = chart.descendants().filter { it.testTag()?.startsWith(CAPTION_PREFIX) == true }
      check(captions.isNotEmpty()) { "weekly chart $index must keep axis captions" }
      captions.forEach { caption ->
        val bounds = caption.boundsInRoot
        check(
          bounds.left >= chart.boundsInRoot.left - TOLERANCE &&
            bounds.right <= chart.boundsInRoot.right + TOLERANCE &&
            bounds.bottom <= chart.boundsInRoot.bottom + TOLERANCE,
        ) {
          "axis caption $bounds lies outside weekly chart $index ${chart.boundsInRoot}"
        }
      }
      compose.assertLayoutInvariants(compose.onRoot(), exerciseNames = setOf(LONG_EXERCISE))
    }
  }

  private fun SemanticsNode.descendants(): List<SemanticsNode> = children.flatMap {
    listOf(it) + it.descendants()
  }

  private fun SemanticsNode.testTag(): String? = config.getOrNull(SemanticsProperties.TestTag)

  private fun render() {
    compose.setContent {
      matrix.Content {
        AppTheme {
          Surface {
            HistorySwitcherScreen(
              view = HistoryView.Progress,
              onSelectView = {},
              listState = HistoryListUiState.Loading,
              progressState = longProgress(),
              onOpen = {},
              onSelectExercise = {},
              onRetryLoad = {},
            )
          }
        }
      }
    }
    compose.waitForIdle()
  }

  private fun scrollToEnd() {
    // The screen scrolls vertically; a horizontal chip row inside it also has a scroll action.
    compose
      .onNode(hasScrollAction() and SemanticsMatcher.keyIsDefined(VerticalScrollAxisRange))
      .performSemanticsAction(SemanticsActions.ScrollBy) { action ->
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
    private val CAPTION_PREFIX = WeeklyBarChartTags.axisCaption(0).removeSuffix("0")

    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{index}: {0}")
    fun configurations(): List<Array<Any>> = LayoutMatrix.cases()

    /** The screenshot fixtures with the longest names, three-digit weights and places. */
    private fun longProgress(): ProgressUiState.Content {
      val place = PlaceLabel.Named(LONG_PLACE)
      val running = requireNotNull(repeatedRunsProgress.running)
      val repeated = running.repeated.first()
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
        metcons =
          listOf(
            sampleProgress.metcons
              .first()
              .copy(exercises = listOf(MetconExerciseUi("stretch", LONG_EXERCISE))),
          ),
        running =
          running.copy(
            repeated =
              listOf(
                repeated.copy(
                  place = place,
                  points = listOf(ChartPoint("Nov", 3_600f), ChartPoint("Dec", 3_725f)),
                ),
              ),
          ),
      )
    }
  }
}
