package com.nullnumber1.aifit.widget

import android.content.Context
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.widget.acceptance.renderScene
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val EN_LIGHT = "en-w411dp-h1300dp-notnight-420dpi"
private const val EN_DARK = "en-w411dp-h1300dp-night-420dpi"
private const val RU_LIGHT = "ru-w411dp-h1300dp-notnight-420dpi"
private const val RU_DARK = "ru-w411dp-h1300dp-night-420dpi"
private const val SHEET_TAG = "widget-sheet"

/**
 * Both states of the widget on one sheet: a real 2x2 cell with and without a workout, the same in a
 * 4x2 cell, and a started workout in a 4x3 cell, which has room for the button at every font scale.
 * The second row has the tightest cases: Continue in a 2x2 cell and Generate in the lowest cell.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = EN_LIGHT)
class WidgetScreenshotTest {

  @get:Rule val compose = createComposeRule()

  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  private val twoByTwo = DpSize(179.5.dp, 216.8.dp)
  private val lowest = DpSize(179.5.dp, 110.dp)
  private val fourByTwo = DpSize(367.dp, 216.8.dp)
  private val fourByThree = DpSize(367.dp, 330.dp)

  @Test fun englishLight() = capture("en_light")

  @Test @Config(qualifiers = EN_DARK) fun englishDark() = capture("en_dark")

  @Test @Config(fontScale = 2f) fun englishDoubleFontLight() = capture("en_font_scale_2_light")

  @Test
  @Config(qualifiers = EN_DARK, fontScale = 2f)
  fun englishDoubleFontDark() = capture("en_font_scale_2_dark")

  @Test @Config(qualifiers = RU_LIGHT) fun russianLight() = capture("ru_light")

  @Test @Config(qualifiers = RU_DARK) fun russianDark() = capture("ru_dark")

  @Test
  @Config(qualifiers = RU_LIGHT, fontScale = 2f)
  fun russianDoubleFontLight() = capture("ru_font_scale_2_light")

  @Test
  @Config(qualifiers = RU_DARK, fontScale = 2f)
  fun russianDoubleFontDark() = capture("ru_font_scale_2_dark")

  private fun capture(name: String) {
    val russian = context.resources.configuration.locales[0].language == "ru"
    val title =
      if (russian) "Тяга, жим лёжа и фермерская прогулка" else "Deadlift, Press and Farmer Walk"
    val noWorkout = WidgetState.NoNext(4)
    val smallWorkout = cell(workout(title, inProgress = false), twoByTwo)
    val smallEmpty = cell(noWorkout, twoByTwo)
    val smallStarted = cell(workout(title, inProgress = true), twoByTwo)
    val lowestEmpty = cell(noWorkout, lowest)
    val wideWorkout = cell(workout(title, inProgress = false), fourByTwo)
    val wideEmpty = cell(noWorkout, fourByTwo)
    val tallWorkout = cell(workout(title, inProgress = true), fourByThree)
    compose.setContent {
      Column(
        modifier = Modifier.testTag(SHEET_TAG).background(Color.Gray).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Cell(smallWorkout, twoByTwo)
          Cell(smallEmpty, twoByTwo)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Cell(smallStarted, twoByTwo)
          Cell(lowestEmpty, lowest)
        }
        Cell(wideWorkout, fourByTwo)
        Cell(wideEmpty, fourByTwo)
        Cell(tallWorkout, fourByThree)
      }
    }
    compose.onNodeWithTag(SHEET_TAG).captureRoboImage("src/test/screenshots/widget_$name.png")
  }

  private fun workout(title: String, inProgress: Boolean): WidgetState.Next =
    WidgetState.Next(
      workoutId = "screenshot-widget",
      title = title,
      blockKinds =
        listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Metcon, BlockKind.Mobility),
      inProgress = inProgress,
      estimatedMinutes = 45,
      exerciseCount = 8,
    )

  /** The views that the launcher shows in a cell of [size]. */
  private fun cell(state: WidgetState, size: DpSize): View = renderScene(context, state, size).root
}

@Composable
private fun Cell(views: View, size: DpSize) {
  AndroidView(factory = { views }, modifier = Modifier.requiredSize(size))
}
