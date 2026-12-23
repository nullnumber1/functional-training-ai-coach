package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * In a window lower than 480 dp the clock of a timed block is shown whole, together with its
 * controls, before any scrolling (#693).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w891dp-h411dp-land-xxhdpi")
class RunLowWindowClockTest {
  @get:Rule val compose = createComposeRule()

  private val theme = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))
  private val scroll = ScrollState(0)
  private val run = mutableStateOf(amrap())

  @Test fun landscapeEnFont1() = checkClock("landscape_en_font_1")

  @Test
  @Config(qualifiers = "en-w891dp-h411dp-land-xxhdpi", fontScale = 2f)
  fun landscapeEnFont2() = checkClock("landscape_en_font_2")

  @Test
  @Config(qualifiers = "ru-w891dp-h411dp-land-xxhdpi")
  fun landscapeRuFont1() = checkClock("landscape_ru_font_1")

  @Test
  @Config(qualifiers = "ru-w891dp-h411dp-land-xxhdpi", fontScale = 2f)
  fun landscapeRuFont2() = checkClock("landscape_ru_font_2")

  @Test
  @Config(qualifiers = "en-w411dp-h450dp-xxhdpi")
  fun splitScreenEnFont1() = checkClock("split_en_font_1")

  @Test
  @Config(qualifiers = "ru-w411dp-h450dp-xxhdpi", fontScale = 2f)
  fun splitScreenRuFont2() = checkClock("split_ru_font_2")

  @Test
  @Config(qualifiers = "ru-w640dp-h360dp-land-xxhdpi", fontScale = 2f)
  fun smallLandscapePhone() = checkClock("small_landscape_ru_font_2")

  /** Beside the plan the clock does not scroll away. */
  @Test
  fun clockStaysWhileThePlanScrolls() {
    render()
    val before = bounds(RUN_TIMER_RING_TAG)
    assertTrue(scroll.maxValue > 0, "the plan fits the window, so the check is vacuous")
    runBlocking { scroll.scrollTo(scroll.maxValue) }
    compose.waitForIdle()
    assertEquals(before, bounds(RUN_TIMER_RING_TAG))
  }

  @Test
  fun onlyTimedBlocksInALowWindowMoveTheClock() {
    val strength = sampleRunState(withTimer = false)
    assertEquals(RunClockPlace.Beside, runClockPlace(891.dp, 411.dp, amrap()))
    assertEquals(RunClockPlace.UnderHeader, runClockPlace(411.dp, 450.dp, amrap()))
    assertEquals(RunClockPlace.Card, runClockPlace(411.dp, 480.dp, amrap()))
    assertEquals(RunClockPlace.Card, runClockPlace(891.dp, 411.dp, strength))
    assertEquals(RunClockPlace.Card, runClockPlace(891.dp, 411.dp, sampleRestState()))
  }

  private fun checkClock(name: String) {
    render()
    listOf("amrap" to amrap(), "for_time" to forTime()).forEach { (block, state) ->
      run.value = state
      compose.waitForIdle()
      val ring = bounds(RUN_TIMER_RING_TAG)
      val window = compose.onRoot().fetchSemanticsNode().boundsInRoot
      val controls = bounds(RUN_BOTTOM_CONTROLS_TAG)
      assertTrue(
        ring.left >= window.left && ring.right <= window.right && ring.top >= window.top,
        "$block: the clock $ring leaves the window $window",
      )
      // boundsInRoot is clipped to the viewport, so a cut ring is not round any more.
      assertEquals(ring.width, ring.height, 1f, "$block: the clock is cut: $ring")
      assertTrue(ring.bottom <= controls.top, "$block: $controls covers the clock $ring")
      compose.assertScreenLayout()
      compose.assertContrastGuard()
      compose.onRoot().captureRoboImage("src/test/screenshots/run_low_${block}_$name.png")
      compose.assertContrastGuardAcrossThemes(theme)
    }
  }

  private fun render() {
    compose.setContent {
      AppTheme(theme.value) {
        WorkoutRunScreenContent(
          run.value,
          {},
          {},
          {},
          {},
          {},
          {},
          scrollState = scroll,
          logContent = { RunPlanList(sampleBlock().items) },
        )
      }
    }
    compose.waitForIdle()
  }

  private fun bounds(tag: String): Rect =
    compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

  private fun amrap(): RunUiState = sampleAmrapState().withClock(LONG_CLOCK, countUp = false)

  private fun forTime(): RunUiState =
    sampleAmrapState()
      .let { it.copy(block = it.block.copy(format = BlockFormat.ForTime), isLastBlock = true) }
      .withClock(LONG_CLOCK, countUp = true)

  private fun RunUiState.withClock(seconds: Int, countUp: Boolean) =
    copy(timer = timer?.copy(remaining = seconds.seconds, countUp = countUp))

  private companion object {
    /** 12:34, the widest clock: four digits. */
    const val LONG_CLOCK = 754
  }
}
