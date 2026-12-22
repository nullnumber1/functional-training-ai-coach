package com.nullnumber1.aifit.features.history.progress

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.chart.ChartPoint
import com.nullnumber1.aifit.core.ui.component.chart.ChartSegment
import com.nullnumber1.aifit.core.ui.component.chart.barHeights
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.HistorySwitcherScreen
import com.nullnumber1.aifit.features.history.HistoryView
import com.nullnumber1.aifit.features.history.PlaceLabel
import com.nullnumber1.aifit.features.history.R
import com.nullnumber1.aifit.features.history.list.HistoryListUiState
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Fixed spoken form of `sampleProgress.attendance`: every week counts its workouts. */
private const val ATTENDANCE_SPOKEN =
  "2 workouts on 1, 3 workouts on 2, 0 workouts on 3, 4 workouts on 4, 3 workouts on 5, " +
    "5 workouts on 6, 2 workouts on 7, 4 workouts on 8, 3 workouts on 9, 5 workouts on 10, " +
    "4 workouts on 11, 3 workouts on 12"

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ProgressScreenSemanticsTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `chip and workouts switch report their events`() {
    val views = mutableListOf<HistoryView>()
    val exercises = mutableListOf<String>()
    setContent(
      sampleProgress,
      onSelectView = { views += it },
      onSelectExercise = { exercises += it },
    )

    compose.onNodeWithText("Bench press").performScrollTo().performClick()
    compose.onNodeWithText(label(R.string.history_view_workouts), substring = true).performClick()
    assertEquals(listOf("bench-press"), exercises)
    assertEquals(listOf(HistoryView.Workouts), views)
    compose.onNodeWithText("Back squat").assertIsSelected()
    compose.onNodeWithText("Bench press").assertIsNotSelected()
  }

  @Test
  fun `view switch returns to workouts and ignores the selected option`() {
    val views = mutableListOf<HistoryView>()
    setContent(sampleProgress, onSelectView = { views += it })

    val workouts = label(R.string.history_view_workouts)
    // Pick the switch by its checkbox role: the label also appears in the overflow menu semantics.
    val progressButton =
      hasText(label(R.string.history_view_progress)) and
        SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox)
    compose.onNodeWithText(workouts, substring = true).assertIsNotSelected()
    compose.onNode(progressButton).assertIsSelected()

    compose.onNode(progressButton).performClick()
    compose.onNodeWithText(workouts, substring = true).performClick()
    assertEquals(listOf(HistoryView.Workouts), views)
  }

  @Test
  fun `full data names every chart and shows the trend`() {
    setContent(sampleProgress)

    compose.onNodeWithText(label(R.string.progress_attendance)).assertExists()
    chart(ATTENDANCE_SPOKEN, exact = true)
    compose.onNodeWithText(label(R.string.progress_trend_up)).assertExists()
    chart(label(R.string.progress_top_description, "Back squat"))
    chart(label(R.string.progress_volume_description, "Back squat"))
    chart(label(R.string.progress_metcon_description, "Burpee, Row"))
    chart(label(R.string.progress_metcon_description, "Thruster"))
  }

  @Test
  fun `running section charts distance and pace when runs exist`() {
    setContent(runningProgress)

    compose.onNodeWithText(label(R.string.progress_running)).assertExists()
    chart(label(R.string.progress_running_distance))
    chart(label(R.string.progress_running_pace))
  }

  @Test
  fun `a run without time keeps the distance chart and hides the pace line`() {
    setContent(runningProgress.copy(running = runningProgress.running?.copy(pace = emptyList())))

    compose.onNodeWithText(label(R.string.progress_running)).assertExists()
    chart(label(R.string.progress_running_distance))
    compose
      .onNodeWithContentDescription(label(R.string.progress_running_pace), substring = true)
      .assertDoesNotExist()
  }

  @Test
  fun `a short run week keeps a visible bar and speaks its distance`() {
    val shortWeek = ChartPoint("Dec 7", 0.4f)
    val state =
      runningProgress.copy(
        running =
          RunningProgressUi(
            distanceByWeek =
              List(ATTENDANCE_WEEKS - 2) { ChartPoint("${it + 1}", 0f) } +
                ChartPoint("Nov 30", 12.4f) +
                shortWeek,
            pace = emptyList(),
          ),
      )
    lateinit var density: Density
    compose.setContent {
      AppTheme {
        density = LocalDensity.current
        HistorySwitcherScreen(
          view = HistoryView.Progress,
          onSelectView = {},
          listState = HistoryListUiState.Loading,
          progressState = state,
          onOpen = {},
          onSelectExercise = {},
          onRetryLoad = {},
        )
      }
    }

    val spoken =
      chart(label(R.string.progress_running_distance))
        .fetchSemanticsNode()
        .config[SemanticsProperties.ContentDescription]
        .single()
    assertTrue(spoken.contains("0.4 km"))

    val minBarHeight = with(density) { AppTheme.sizes.chartBarMin.toPx() }
    val heights = barHeights(state.running!!.distanceByWeek.map { it.value }, 100f, minBarHeight)

    assertEquals(minBarHeight, heights.last(), 0.01f)
    assertTrue(heights.last() > 0f)
  }

  @Test
  fun `running section is hidden when there are no runs`() {
    setContent(sampleProgress)

    compose.onNodeWithText(label(R.string.progress_running)).assertDoesNotExist()
    compose
      .onNodeWithContentDescription(label(R.string.progress_running_distance), substring = true)
      .assertDoesNotExist()
    compose
      .onNodeWithContentDescription(label(R.string.progress_running_pace), substring = true)
      .assertDoesNotExist()
  }

  @Test
  fun `metcon format is a badge above the exercise names`() {
    setContent(sampleProgress)

    compose.onNodeWithText("AMRAP").assertExists()
    compose.onNodeWithText("For time").assertExists()
    // Every name is a separate element, never one comma-glued line with the format (#608).
    compose.onNodeWithText("Burpee").assertExists()
    compose.onNodeWithText("Row").assertExists()
    compose.onNodeWithText("AMRAP Burpee", substring = true).assertDoesNotExist()
    compose.onNodeWithText("Burpee, Row", substring = true).assertDoesNotExist()
  }

  @Test
  fun `charts announce lowest highest and latest values with units`() {
    setContent(sampleProgress)

    chart(
      "Top set weight for Back squat: lowest 80 kg, highest 87.5 kg, latest 87.5 kg",
      exact = true,
    )
    chart("Results for Thruster: lowest 198 s, highest 255 s, latest 198 s", exact = true)
    chart(
      "Results for Burpee, Row: lowest 4 rounds 8 reps, highest 5 rounds 15 reps, " +
        "latest 5 rounds 15 reps",
      exact = true,
    )
  }

  @Test
  fun `attendance is spoken with the workout unit for every week`() {
    setContent(sampleProgress)

    val spoken =
      chart(ATTENDANCE_SPOKEN, exact = true)
        .fetchSemanticsNode()
        .config[SemanticsProperties.ContentDescription]
        .single()
    assertEquals(sampleProgress.attendance.size, Regex("workouts? on").findAll(spoken).count())
    assertFalse(spoken.contains("min"))
  }

  @Test
  fun `attendance legend names every place once when the bars are split`() {
    setContent(sampleProgress)

    compose.onAllNodesWithText("Gym").assertCountEquals(1)
    compose.onAllNodesWithText("Outdoors").assertCountEquals(1)
    compose.onAllNodesWithText(label(R.string.history_place)).assertCountEquals(1)
  }

  @Test
  fun `legend is shown when two places occur in different weeks`() {
    setContent(separatePlacesProgress)

    compose.onAllNodesWithText("Gym").assertCountEquals(1)
    compose.onAllNodesWithText("Outdoors").assertCountEquals(1)
    compose.onAllNodesWithText(label(R.string.history_place)).assertCountEquals(1)
    chart(ATTENDANCE_SPOKEN, exact = true)
  }

  @Test
  fun `one place shows no legend and keeps the unstacked chart`() {
    setContent(singlePlaceProgress)

    compose.onAllNodesWithText(label(R.string.history_place)).assertCountEquals(0)
    compose.onAllNodesWithText("Outdoors").assertCountEquals(0)
    chart(ATTENDANCE_SPOKEN, exact = true)
  }

  @Test
  fun `two places and no place show only the named places in the legend`() {
    setContent(twoPlacesAndNoPlaceProgress)

    compose.onAllNodesWithText("Gym").assertCountEquals(1)
    compose.onAllNodesWithText("Outdoors").assertCountEquals(1)
    compose.onAllNodesWithText("no place").assertCountEquals(0)
    compose.onAllNodesWithText(label(R.string.history_place)).assertCountEquals(1)
    chart(ATTENDANCE_SPOKEN, exact = true)
  }

  @Test
  fun `only no place workouts keep the plain chart and show no legend`() {
    setContent(noPlaceProgress)

    compose.onAllNodesWithText(label(R.string.history_place)).assertCountEquals(0)
    chart(ATTENDANCE_SPOKEN, exact = true)
  }

  @Test
  fun `one place or only no place passes no segments to the chart`() {
    val palette = List(5) { Color(it + 1, it + 2, it + 3) }
    val noneColor = Color(9, 9, 9)
    val empty =
      PlaceStacks(emptyList(), emptyMap(), List(ATTENDANCE_WEEKS) { emptyList<ChartSegment>() })

    assertEquals(
      empty,
      placeStacks(
        attendanceWindow(singlePlaceProgress.attendance),
        singlePlaceProgress.attendanceByPlace,
        palette,
        noneColor,
      ),
    )
    assertEquals(
      empty,
      placeStacks(
        attendanceWindow(noPlaceProgress.attendance),
        noPlaceProgress.attendanceByPlace,
        palette,
        noneColor,
      ),
    )
  }

  @Test
  fun `stacking shares one color rule and never puts no place in the legend`() {
    val palette = List(5) { Color(it + 1, it + 2, it + 3) }
    val noneColor = Color(9, 9, 9)

    val stacks =
      placeStacks(
        attendanceWindow(twoPlacesAndNoPlaceProgress.attendance),
        twoPlacesAndNoPlaceProgress.attendanceByPlace,
        palette,
        noneColor,
      )

    assertEquals(listOf(PlaceLabel.DefaultPlace, PlaceLabel.Named("Outdoors")), stacks.places)
    assertEquals(palette[0], stacks.colorByPlace.getValue(PlaceLabel.DefaultPlace))
    assertEquals(palette[1], stacks.colorByPlace.getValue(PlaceLabel.Named("Outdoors")))
    assertTrue(stacks.segments.any { stack -> stack.any { it.color == noneColor } })
  }

  @Test
  fun `a single workout week reads in the singular`() {
    val attendance = List(ATTENDANCE_WEEKS) { ChartPoint("${it + 1}", if (it == 0) 1f else 3f) }
    setContent(sampleProgress.copy(attendance = attendance))

    chart("1 workout on 1, 3 workouts on 2")
  }

  @Test
  fun `one logged lift shows the hint instead of a trend`() {
    setContent(sparseProgress)

    compose.onNodeWithText(label(R.string.progress_trend_hint)).assertExists()
    compose.onNodeWithText(label(R.string.progress_trend_up)).assertDoesNotExist()
    compose.onNodeWithText(label(R.string.progress_metcons_hint)).assertExists()
  }

  @Test
  fun `empty strength section explains why it has no charts`() {
    setContent(sampleProgress.copy(exercises = emptyList(), selectedExerciseId = null))

    compose.onNodeWithText(label(R.string.progress_strength)).assertExists()
    compose.onNodeWithText(label(R.string.progress_strength_hint)).assertExists()
    compose.onNodeWithText("Back squat").assertDoesNotExist()
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `empty strength section explains why it has no charts in Russian`() {
    setContent(sampleProgress.copy(exercises = emptyList(), selectedExerciseId = null))

    compose.onNodeWithText(label(R.string.progress_strength_hint)).assertExists()
  }

  @Test
  fun `no selection asks the host to pick a lift`() {
    setContent(sampleProgress.copy(selectedExerciseId = null))

    compose.onNodeWithText(label(R.string.progress_select_lift)).assertExists()
  }

  @Test
  fun `attendance window always covers twelve weeks`() {
    val sparse = attendanceWindow(listOf(ChartPoint("12", 1f)))

    assertEquals(ATTENDANCE_WEEKS, sparse.size)
    assertEquals(0f, sparse.first().value)
    assertEquals("", sparse.first().label)
    assertEquals(ChartPoint("12", 1f), sparse.last())

    val recent = attendanceWindow(List(14) { ChartPoint("${it + 1}", 1f) })
    assertEquals(ATTENDANCE_WEEKS, recent.size)
    assertEquals("3", recent.first().label)
  }

  @Test
  fun `error keeps the History top bar and its switch`() {
    val views = mutableListOf<HistoryView>()
    setContent(ProgressUiState.Error, onSelectView = { views += it })

    compose.onNodeWithText(label(R.string.history_title)).assertExists()
    compose
      .onNodeWithText(label(R.string.history_view_progress), substring = true)
      .assertIsSelected()
    compose.onNodeWithText(label(R.string.progress_error_title)).assertExists()
    compose.onNodeWithText(label(R.string.history_view_workouts), substring = true).performClick()
    assertEquals(listOf(HistoryView.Workouts), views)
  }

  @Test
  fun `each repeated run card speaks its place and its latest and best time`() {
    setContent(repeatedRunsProgress)

    val place = "Riverside Park"
    val distance = "5 km"
    // The title keeps the number and the unit on one line; the chart description uses a plain
    // space.
    val titleDistance = titleDistanceLabel(5f, "km", Locale.ENGLISH)
    compose
      .onNodeWithText(label(R.string.progress_repeated_run_title, place, titleDistance))
      .assertExists()
    compose.onAllNodesWithText(label(R.string.progress_repeated_run_hint)).assertCountEquals(2)
    val title = label(R.string.progress_repeated_run_results, place, distance)
    chart(
      label(R.string.progress_chart_summary, title, "26 min 10 s", "27 min 40 s", "27 min 40 s"),
      exact = true,
    )
    compose.onNodeWithContentDescription("27 min 40 s").assertExists()
    compose.onNodeWithContentDescription("26 min 10 s").assertExists()
  }

  @Test
  fun `an old repeated run does not create an empty distance chart`() {
    val running = requireNotNull(repeatedRunsProgress.running)
    setContent(
      repeatedRunsProgress.copy(
        running = running.copy(distanceByWeek = List(ATTENDANCE_WEEKS) { ChartPoint("", 0f) }),
      ),
    )

    compose.onNodeWithText(label(R.string.progress_running)).assertExists()
    compose.onNodeWithText(label(R.string.progress_running_distance)).assertDoesNotExist()
    compose
      .onNodeWithContentDescription(label(R.string.progress_running_distance), substring = true)
      .assertDoesNotExist()
    chart(label(R.string.progress_repeated_run_results, "Riverside Park", "5 km"))
  }

  @Test
  fun `short latest and best times share one row at normal font scale`() {
    setContent(repeatedRunsProgress)
    compose.waitForIdle()
    compose.onNodeWithContentDescription("26 min 10 s").performScrollTo()

    val latest = captionBounds(label(R.string.progress_repeated_run_latest))
    val best = captionBounds(label(R.string.progress_repeated_run_best))

    assertTrue(latest.width > 0f && best.width > 0f)
    assertEquals(latest.top, best.top, 0.5f, "latest $latest, best $best")
    assertTrue(latest.left < best.left, "latest $latest, best $best")
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `long latest and best times stack on a narrow screen at double font`() {
    val running = requireNotNull(repeatedRunsProgress.running)
    val repeated = running.repeated.first().copy(latestSec = 3_725, bestSec = 3_600)
    setContent(repeatedRunsProgress.copy(running = running.copy(repeated = listOf(repeated))))
    compose.waitForIdle()
    compose.onNodeWithContentDescription("1 ч 00 мин").performScrollTo()

    val latest = captionBounds(label(R.string.progress_repeated_run_latest))
    val best = captionBounds(label(R.string.progress_repeated_run_best))

    assertTrue(latest.width > 0f && best.width > 0f)
    assertTrue(
      latest.bottom <= best.top || best.bottom <= latest.top,
      "latest $latest, best $best",
    )
  }

  private fun captionBounds(text: String) =
    compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes()[0].boundsInRoot

  private fun chart(description: String, exact: Boolean = false) =
    compose.onNodeWithContentDescription(description, substring = !exact).assertExists()

  private fun setContent(
    state: ProgressUiState,
    onSelectView: (HistoryView) -> Unit = {},
    onSelectExercise: (String) -> Unit = {},
  ) {
    compose.setContent {
      AppTheme {
        HistorySwitcherScreen(
          view = HistoryView.Progress,
          onSelectView = onSelectView,
          listState = HistoryListUiState.Loading,
          progressState = state,
          onOpen = {},
          onSelectExercise = onSelectExercise,
          onRetryLoad = {},
        )
      }
    }
  }

  private fun label(resId: Int, vararg args: Any): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId, *args)
}
