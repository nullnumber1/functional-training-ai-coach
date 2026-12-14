package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.workout.log.SetLogTable
import com.nullnumber1.aifit.features.workout.log.SetRowUi
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The run screen while resting: the table sits straight on the phase-tinted background, so the
 * headings, exercise names and segmented row groups are captured in both locales, themes and font
 * scales.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunRestLogScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test fun `rest log light`() = capture(ThemeMode.Light, englishRows(), "run_rest_log_en_light")

  @Test fun `rest log dark`() = capture(ThemeMode.Dark, englishRows(), "run_rest_log_en_dark")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `rest log large font light`() =
    capture(
      ThemeMode.Light,
      englishRows(),
      "run_rest_log_en_large_font_light",
      scrollToTable = true,
    )

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `rest log large font dark`() =
    capture(ThemeMode.Dark, englishRows(), "run_rest_log_en_large_font_dark", scrollToTable = true)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `rest log russian light`() =
    capture(ThemeMode.Light, russianRows(), "run_rest_log_ru_light", russianState())

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `rest log russian dark`() =
    capture(ThemeMode.Dark, russianRows(), "run_rest_log_ru_dark", russianState())

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `rest log russian large font light`() =
    capture(
      ThemeMode.Light,
      russianRows(),
      "run_rest_log_ru_large_font_light",
      russianState(),
      scrollToTable = true,
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `rest log russian large font dark`() =
    capture(
      ThemeMode.Dark,
      russianRows(),
      "run_rest_log_ru_large_font_dark",
      russianState(),
      scrollToTable = true,
    )

  private fun capture(
    mode: ThemeMode,
    rows: List<SetRowUi>,
    name: String,
    state: RunUiState = sampleRestState(),
    scrollToTable: Boolean = false,
  ) {
    val settings = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent {
      AppTheme(settings.value) {
        WorkoutRunScreen(
          RunScreenState.Ready(state),
          {},
          {},
          {},
          {},
          {},
          {},
          {},
          logContent = { SetLogTable(rows, onTap = {}, onLongPress = {}) },
        )
      }
    }
    compose.waitForIdle()
    if (scrollToTable) {
      // At double font scale the table starts below the fold; scroll it into view so the golden
      // actually guards the headings and the segmented groups.
      compose.onNode(hasScrollAction()).performTouchInput { swipeUp() }
      compose.waitForIdle()
      compose.onNodeWithTag("set_log_head_0").assertIsDisplayed()
      val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
      val rowBounds =
        compose
          .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionItemInfo))
          .fetchSemanticsNodes()
          .map { it.boundsInRoot }
      assertTrue(rowBounds.size == rows.size, "not all log rows were measured")
      assertTrue(
        rowBounds.all { it.top >= root.top && it.bottom <= root.bottom },
        "log table is not fully in frame: $rowBounds",
      )
    }
    compose.assertNoMidWordLineBreaks(useUnmergedTree = true)
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }

  private fun englishRows() =
    listOf(
      SetRowUi(0, 0, "Back squat", 60.0, 5, 60.0, 5, true),
      SetRowUi(0, 1, "Back squat", 60.0, 5, 62.5, 5, true),
      SetRowUi(0, 2, "Back squat", 60.0, 5, null, null, false),
      SetRowUi(1, 0, "Romanian deadlift", null, 10, null, 10, true),
      SetRowUi(1, 1, "Romanian deadlift", null, 10, null, null, false),
    )

  private fun russianRows() =
    listOf(
      SetRowUi(0, 0, "Приседания со штангой", 60.0, 5, 60.0, 5, true),
      SetRowUi(0, 1, "Приседания со штангой", 60.0, 5, 62.5, 5, true),
      SetRowUi(0, 2, "Приседания со штангой", 60.0, 5, null, null, false),
      SetRowUi(1, 0, "Румынская тяга", null, 10, null, 10, true),
      SetRowUi(1, 1, "Румынская тяга", null, 10, null, null, false),
    )

  /** The plan island and the log table must name the same two exercises. */
  private fun russianState(): RunUiState {
    val state = sampleRestState()
    val names = listOf("Приседания со штангой", "Румынская тяга")
    return state.copy(
      block =
        state.block.copy(
          items =
            state.block.items.mapIndexed { index, item ->
              item.copy(name = names[index % names.size], nameEnglish = null)
            },
        ),
    )
  }
}
