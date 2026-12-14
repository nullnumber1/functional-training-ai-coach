package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.workout.model.ItemUi
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The run screen while resting: the plan list sits straight on the phase-tinted background, so its
 * headings and segmented sets are captured in both locales, themes and font scales.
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
      scrollToPlan = true,
    )

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `rest log large font dark`() =
    capture(
      ThemeMode.Dark,
      englishRows(),
      "run_rest_log_en_large_font_dark",
      scrollToPlan = true,
    )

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
      scrollToPlan = true,
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `rest log russian large font dark`() =
    capture(
      ThemeMode.Dark,
      russianRows(),
      "run_rest_log_ru_large_font_dark",
      russianState(),
      scrollToPlan = true,
    )

  private fun capture(
    mode: ThemeMode,
    rows: List<ItemUi>,
    name: String,
    state: RunUiState = sampleRestState(),
    scrollToPlan: Boolean = false,
  ) {
    val settings = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent {
      AppTheme(settings.value) {
        WorkoutRunScreen(
          RunScreenState.Ready(state.copy(block = state.block.copy(items = rows))),
          {},
          {},
          {},
          {},
          {},
          {},
          {},
          logContent = { RunPlanList(rows) },
        )
      }
    }
    compose.waitForIdle()
    if (scrollToPlan) {
      // At double font scale the last set starts below the fold; scroll it into view so the golden
      // actually guards the segmented list at the bottom of the screen.
      val lastTag =
        "$RUN_PLAN_SET_TAG:${rows.last().index}:${checkNotNull(rows.last().item.sets) - 1}"
      compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag(lastTag))
      compose.waitForIdle()
      compose.onNodeWithTag(lastTag).assertIsDisplayed()
      val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
      val bounds =
        compose
          .onAllNodesWithTag(lastTag, useUnmergedTree = true)[0]
          .fetchSemanticsNode()
          .boundsInRoot
      assertTrue(
        bounds.top >= root.top && bounds.bottom <= root.bottom,
        "last set is not fully in frame: $bounds, root $root",
      )
    }
    compose.assertNoMidWordLineBreaks(useUnmergedTree = true)
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }

  private fun englishRows() = sampleBlock().items

  private fun russianRows() =
    sampleBlock().items.mapIndexed { index, item ->
      item.copy(
        index = index,
        name = listOf("Приседания со штангой", "Румынская тяга")[index],
        nameEnglish = null,
      )
    }

  /** The plan island and the log list must name the same two exercises. */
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
