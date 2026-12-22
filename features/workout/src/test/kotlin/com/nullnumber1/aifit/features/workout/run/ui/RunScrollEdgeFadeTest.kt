package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.component.ScrollEdgeFadeBottom
import com.nullnumber1.aifit.core.ui.component.ScrollEdgeFadeTop
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The plan of the run screen fades into the phase colour at both scroll edges (#638). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h700dp-xxhdpi")
class RunScrollEdgeFadeTest {
  @get:Rule val compose = createComposeRule()

  private val theme = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))
  private var run by mutableStateOf(sampleRunState(withTimer = false))
  private var planHeight by mutableStateOf(LONG_PLAN)
  private var clicks = 0
  private lateinit var scroll: ScrollState
  private lateinit var scheme: ColorScheme

  @Test
  fun `each edge fades only while content is behind it`() {
    render()
    assertFades(top = false, bottom = true)
    scrollTo(scroll.maxValue / 2)
    assertFades(top = true, bottom = true)
    scrollTo(scroll.maxValue)
    assertFades(top = true, bottom = false)
  }

  @Test
  fun `edges end in the background of every phase in every theme`() {
    render(planList = true)
    THEMES.forEach { settings ->
      theme.value = settings
      RunPhase.entries.forEach { phase ->
        run = sampleAmrapState().let { it.copy(timer = it.timer?.copy(phase = phase)) }
        compose.waitForIdle()
        scrollTo(scroll.maxValue / 2)
        val expected = phaseColors(scheme, phase).container.toArgb()
        edgeRows().forEach { (edge, row) ->
          row.forEach { assertColor(expected, it, "$settings, $phase, $edge") }
        }
      }
    }
  }

  @Test
  fun `edges follow the colour animation in every frame`() {
    run = sampleAmrapState()
    render(planList = true)
    scrollTo(scroll.maxValue / 2)
    val from = phaseColors(scheme, RunPhase.Work).container.toArgb()
    val to = phaseColors(scheme, RunPhase.Rest).container.toArgb()

    compose.mainClock.autoAdvance = false
    run = run.copy(timer = run.timer?.copy(phase = RunPhase.Rest))
    var between = 0
    repeat(ANIMATION_FRAMES) { frame ->
      compose.mainClock.advanceTimeByFrame()
      val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
      val viewport = viewport()
      // The side padding of the plan is bare background.
      val background = bitmap.getPixel(1, viewport.center.y.toInt())
      if (background != from && background != to) between++
      listOf(ceil(viewport.top).toInt(), floor(viewport.bottom).toInt() - 1).forEach { y ->
        for (x in 0 until bitmap.width step COLUMN_STEP) {
          assertColor(background, bitmap.getPixel(x, y), "frame $frame at $x, $y")
        }
      }
    }
    assertTrue(between > 0, "no frame of the colour animation was captured")
  }

  @Test
  fun `fades leave with a shorter block and return with a longer one`() {
    render()
    scrollTo(scroll.maxValue / 2)
    val long = run
    planHeight = 0.dp
    run = long.copy(block = long.block.copy(items = emptyList()))
    compose.waitForIdle()
    assertEquals(0, scroll.maxValue, "the short block does not fit the window")
    assertFades(top = false, bottom = false)
    planHeight = LONG_PLAN
    run = long
    compose.waitForIdle()
    assertFades(top = scroll.value > 0, bottom = true)
  }

  @Test
  fun `restored screen fades at the restored position`() {
    val restoration = StateRestorationTester(compose)
    restoration.setContent { Screen(planList = false) }
    compose.waitForIdle()
    scrollTo(scroll.maxValue)
    val position = scroll.value

    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()

    assertEquals(position, scroll.value)
    assertFades(top = true, bottom = false)
  }

  @Test
  fun `faded band passes the tap to the row under it`() {
    render()
    val exercise = compose.onNode(hasText(run.block.items.first().name) and hasClickAction())
    val node = exercise.fetchSemanticsNode()
    val viewport = viewport()
    scrollTo((node.positionInRoot.y + node.size.height / 2f - viewport.top).toInt())
    assertFades(top = true, bottom = true)
    val y = viewport.top + with(compose.density) { AppTheme.spacing.xs.toPx() }
    compose.onRoot().performTouchInput { click(Offset(node.boundsInRoot.center.x, y)) }
    compose.waitForIdle()
    assertEquals(1, clicks)
  }

  @Test
  fun `bottom fade follows the controls when the rest bar appears`() {
    render()
    scrollTo(scroll.maxValue / 2)
    listOf(sampleRestState(), sampleRunState(withTimer = false)).forEach { state ->
      run = state
      compose.waitForIdle()
      assertFades(top = true, bottom = true)
      val controls = bounds(RUN_BOTTOM_CONTROLS_TAG)
      assertEquals(controls.top, viewport().bottom, 1f, "the viewport left the controls")
    }
  }

  @Test fun scrolledEnFont1() = captureScrolled("en_font_1")

  @Test
  @Config(qualifiers = "en-w411dp-h700dp-xxhdpi", fontScale = 2f)
  fun scrolledEnFont2() = captureScrolled("en_font_2")

  @Test
  @Config(qualifiers = "ru-w411dp-h700dp-xxhdpi")
  fun scrolledRuFont1() = captureScrolled("ru_font_1")

  @Test
  @Config(qualifiers = "ru-w411dp-h700dp-xxhdpi", fontScale = 2f)
  fun scrolledRuFont2() = captureScrolled("ru_font_2")

  private fun captureScrolled(name: String) {
    render(planList = true)
    listOf("rest_button" to sampleRunState(withTimer = false), "timed" to sampleAmrapState())
      .forEach { (controls, state) ->
        run = state
        compose.waitForIdle()
        scrollTo(scroll.maxValue / 2)
        listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark).forEach { (suffix, mode) ->
          theme.value = ThemeSettings(mode = mode)
          compose.waitForIdle()
          compose.assertScreenLayout()
          compose.assertContrastGuard()
          compose
            .onRoot()
            .captureRoboImage(
              "src/test/screenshots/run_scroll_edges_${controls}_${name}_$suffix.png",
            )
        }
      }
  }

  private fun render(planList: Boolean = false) {
    compose.setContent { Screen(planList) }
    compose.waitForIdle()
  }

  @Composable
  private fun Screen(planList: Boolean) {
    scroll = rememberScrollState()
    AppTheme(theme.value) {
      scheme = MaterialTheme.colorScheme
      WorkoutRunScreenContent(
        run,
        {},
        {},
        {},
        {},
        { clicks++ },
        {},
        scrollState = scroll,
        logContent = {
          if (planList) RunPlanList(sampleBlock().items) else Spacer(Modifier.height(planHeight))
        },
      )
    }
  }

  private fun scrollTo(value: Int) {
    check(scroll.maxValue > 0) { "the plan fits the window, so the check is vacuous" }
    runBlocking { scroll.scrollTo(value) }
    compose.waitForIdle()
  }

  private fun assertFades(top: Boolean, bottom: Boolean) {
    val config = compose.onNodeWithTag(RUN_SCROLL_VIEW_TAG).fetchSemanticsNode().config
    assertEquals(top, config.getOrNull(ScrollEdgeFadeTop) == true, "top fade")
    assertEquals(bottom, config.getOrNull(ScrollEdgeFadeBottom) == true, "bottom fade")
  }

  private fun edgeRows(): Map<String, List<Int>> {
    val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
    val viewport = viewport()
    return mapOf(
        "top" to ceil(viewport.top).toInt(),
        "bottom" to floor(viewport.bottom).toInt() - 1,
      )
      .mapValues { (_, y) ->
        (0 until bitmap.width step COLUMN_STEP).map { x -> bitmap.getPixel(x, y) }
      }
  }

  private fun assertColor(expected: Int, actual: Int, message: String) {
    val delta =
      listOf(16, 8, 0).maxOf { shift ->
        abs((expected shr shift and 0xFF) - (actual shr shift and 0xFF))
      }
    assertTrue(
      delta <= CHANNEL_TOLERANCE,
      "$message: ${Integer.toHexString(actual)} is not ${Integer.toHexString(expected)}",
    )
  }

  private fun viewport(): Rect = bounds(RUN_SCROLL_VIEW_TAG)

  private fun bounds(tag: String): Rect =
    compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

  private companion object {
    val LONG_PLAN: Dp = 2000.dp
    const val COLUMN_STEP = 8
    const val CHANNEL_TOLERANCE = 2
    const val ANIMATION_FRAMES = 20
    val THEMES =
      listOf(
        ThemeSettings(mode = ThemeMode.Light),
        ThemeSettings(mode = ThemeMode.Dark),
        ThemeSettings(mode = ThemeMode.Dark, pureBlack = true),
      )
  }
}
