package com.nullnumber1.aifit.features.workout.acceptance

import android.graphics.Bitmap
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.graphics.get
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.ScrollEdgeFadeBottom
import com.nullnumber1.aifit.core.ui.component.ScrollEdgeFadeTop
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.workout.run.ui.RUN_PLAN_HEADING_TAG
import com.nullnumber1.aifit.features.workout.run.ui.RUN_REST_BUTTON_TAG
import com.nullnumber1.aifit.features.workout.run.ui.RUN_SCROLL_VIEW_TAG
import com.nullnumber1.aifit.features.workout.run.ui.RunPhase
import com.nullnumber1.aifit.features.workout.run.ui.RunPlanList
import com.nullnumber1.aifit.features.workout.run.ui.RunUiState
import com.nullnumber1.aifit.features.workout.run.ui.WorkoutRunScreenContent
import com.nullnumber1.aifit.features.workout.run.ui.sampleBlock
import com.nullnumber1.aifit.features.workout.run.ui.sampleRestState
import com.nullnumber1.aifit.features.workout.run.ui.sampleRunState
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The colour of one animation frame can be rounded twice. */
private const val SAME_COLOR = 2

/** A difference this large inside the fade can only be content. */
private const val CONTENT_COLOR = 16

private const val STATUS_BAR = 48
private const val NAVIGATION_BAR = 24

/**
 * Acceptance tests of #638: the plan of a run fades at both scroll edges into the colour of the
 * current phase. The colour is read from the status bar strip of the same picture, where only the
 * phase background is drawn.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunScrollFadeAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private var run by mutableStateOf(planned(sampleRunState()))
  private var theme by mutableStateOf(ThemeSettings(mode = ThemeMode.Light))
  private var visible by mutableStateOf(true)
  private var windowHeight by mutableStateOf<Dp?>(null)
  private var scroll = ScrollState(0)
  private val opened = mutableListOf<Int>()
  private var rests = 0

  @Test fun `only an edge with more content behind it fades`() = checkEdges()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `only an edge with more content behind it fades in Russian at double font size`() =
    checkEdges()

  @Test
  fun `a plan that fits has no fade`() {
    run = short()
    show()

    assertEquals(0, scroll.maxValue, "setup: the plan fits")
    assertFades(top = false, bottom = false)
  }

  @Test
  fun `both edges end in the colour of every phase in the light theme`() =
    checkPhases(ThemeSettings(mode = ThemeMode.Light))

  @Test
  fun `both edges end in the colour of every phase in the dark theme`() =
    checkPhases(ThemeSettings(mode = ThemeMode.Dark))

  @Test
  fun `both edges end in the colour of every phase in pure black`() =
    checkPhases(ThemeSettings(mode = ThemeMode.Dark, pureBlack = true))

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `both edges end in the phase colour in Russian at double font size`() {
    show()

    checkBothCuts("Work")
  }

  @Test
  fun `the top edge follows every frame of the phase colour`() = checkColorAnimation(bottom = false)

  @Test
  fun `the bottom edge follows every frame of the phase colour`() =
    checkColorAnimation(bottom = true)

  @Test fun `nothing is drawn under the status bar and the controls`() = checkReservedSpace()

  @Test
  fun `nothing is drawn under the status bar and the rest bar`() {
    run = planned(sampleRestState())
    checkReservedSpace()
  }

  @Test
  fun `the run opened again fades for the position it shows`() {
    show()
    scrollTo(scroll.maxValue)
    assertFades(top = true, bottom = false)

    compose.runOnIdle { visible = false }
    compose.waitForIdle()
    compose.runOnIdle { visible = true }
    compose.waitForIdle()

    assertFades(top = scroll.value > 0, bottom = scroll.value < scroll.maxValue)
  }

  @Test
  fun `after process death the fades match the restored position`() {
    val restoration = StateRestorationTester(compose)
    restoration.setContent { Screen() }
    compose.waitForIdle()
    scrollTo(scroll.maxValue)
    val before = scroll.value

    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()

    assertEquals(before, scroll.value, "setup: the position is restored")
    assertFades(top = true, bottom = false)
  }

  @Test
  fun `a tap in the faded bands reaches the row`() {
    show()
    val inside = px(8)

    align(BOTTOM_ITEM, bottomEdge() - inside)
    tapHeading(BOTTOM_ITEM)
    align(TOP_ITEM, topEdge() + inside)
    tapHeading(TOP_ITEM)

    assertEquals(listOf(BOTTOM_ITEM, TOP_ITEM), opened)
  }

  @Test
  fun `two quick taps on Rest both arrive as today`() {
    run = planned(sampleRunState(withTimer = false))
    show()

    compose.onNodeWithTag(RUN_REST_BUTTON_TAG).performTouchInput {
      click()
      click()
    }
    compose.waitForIdle()

    assertEquals(2, rests)
  }

  @Test
  fun `a shorter next block removes the fades and a longer one brings the bottom one back`() {
    show()
    scrollTo(scroll.maxValue / 2)
    assertFades(top = true, bottom = true)

    change { run = short() }
    assertEquals(0, scroll.maxValue, "setup: the next block fits")
    assertFades(top = false, bottom = false)

    change { run = planned(sampleRunState(withTimer = false)) }
    scrollTo(0)
    assertFades(top = false, bottom = true)
  }

  @Test
  fun `the bottom fade moves with the edge when the rest bar appears`() {
    run = planned(sampleRunState(withTimer = false))
    show()
    cutBottom(BOTTOM_ITEM)
    assertEdge(bottomEdge() - 1, "before the rest", bottom = true)

    change { run = planned(sampleRestState()) }
    cutBottom(BOTTOM_ITEM)

    assertEdge(bottomEdge() - 1, "during the rest", bottom = true)
    assertFades(top = true, bottom = true)
  }

  @Test
  fun `the fades move with the edges when the window becomes low`() {
    show()
    cutBottom(BOTTOM_ITEM)
    val tall = bottomEdge()

    change { windowHeight = 450.dp }
    assertTrue(bottomEdge() < tall, "setup: the window is lower")
    checkBothCuts("low window")

    assertFades(top = true, bottom = true)
  }

  private fun checkEdges() {
    show()
    assertTrue(scroll.maxValue > 0, "setup: the plan is longer than the screen")
    assertFades(top = false, bottom = true)

    scrollTo(scroll.maxValue / 2)
    assertFades(top = true, bottom = true)

    scrollTo(scroll.maxValue)
    assertFades(top = true, bottom = false)
  }

  private fun checkPhases(settings: ThemeSettings) {
    theme = settings
    show()
    RunPhase.entries.forEach { phase ->
      change {
        run = planned(if (phase == RunPhase.Rest) sampleRestState() else sampleRunState(phase))
      }
      checkBothCuts(phase.name)
    }
  }

  private fun checkBothCuts(where: String) {
    cutTop(TOP_ITEM)
    assertEdge(topEdge(), where, bottom = false)
    cutBottom(BOTTOM_ITEM)
    assertEdge(bottomEdge() - 1, where, bottom = true)
  }

  /** Both phases have the same layout, so the cut stays where it is while the colour changes. */
  private fun checkColorAnimation(bottom: Boolean) {
    show()
    if (bottom) cutBottom(BOTTOM_ITEM) else cutTop(TOP_ITEM)
    compose.mainClock.autoAdvance = false
    compose.runOnIdle { run = planned(sampleRunState(RunPhase.Countdown)) }
    val colors = mutableSetOf<Int>()

    repeat(FRAMES) { frame ->
      compose.mainClock.advanceTimeByFrame()
      val row = if (bottom) bottomEdge() - 1 else topEdge()
      assertEdge(row, "frame $frame", bottom)
      colors += capture()[1, STATUS_BAR]
    }

    assertTrue(colors.size > 2, "setup: the colour is animated, seen ${colors.size}")
  }

  /** The strips outside the viewport are the same whatever is scrolled behind them. */
  private fun checkReservedSpace() {
    show()
    val before = capture()
    val controls = bottomEdge()

    listOf<() -> Unit>({ cutTop(TOP_ITEM) }, { cutBottom(BOTTOM_ITEM) }).forEach { cut ->
      cut()
      val after = capture()
      val rows = (0 until topEdge()) + (controls until after.height)
      val changed = rows.filter { y ->
        (0 until after.width step 4).any { x -> before[x, y] != after[x, y] }
      }
      assertEquals(emptyList<Int>(), changed.take(8), "rows outside the viewport that changed")
    }
  }

  /**
   * The outermost [row] of the viewport has only the phase colour, and content is seen further
   * inside.
   */
  private fun assertEdge(row: Int, where: String, bottom: Boolean) {
    val picture = capture()
    val background = picture[1, STATUS_BAR]
    val edge = if (bottom) "bottom" else "top"
    val cut = (0 until picture.width).filter { delta(picture[it, row], background) > SAME_COLOR }
    assertTrue(
      cut.isEmpty(),
      "$where: the $edge edge is not the phase colour in ${cut.size} columns from " +
        "${cut.firstOrNull()} to ${cut.lastOrNull()}, row $row",
    )
    val fade = px(AppTheme.spacing.xl.value.roundToInt())
    val inside = if (bottom) row - fade..row else row..row + fade
    val visible = inside.any { y ->
      (0 until picture.width).any { x -> delta(picture[x, y], background) > CONTENT_COLOR }
    }
    assertTrue(visible, "$where: the $edge fade hides all content")
  }

  private fun assertFades(top: Boolean, bottom: Boolean) {
    assertEquals(
      listOf("top" to top, "bottom" to bottom),
      listOf("top" to isFaded(ScrollEdgeFadeTop), "bottom" to isFaded(ScrollEdgeFadeBottom)),
      "fades at ${scroll.value} of ${scroll.maxValue}",
    )
  }

  private fun isFaded(edge: SemanticsPropertyKey<Boolean>): Boolean =
    compose
      .onAllNodes(SemanticsMatcher.keyIsDefined(edge), useUnmergedTree = true)
      .fetchSemanticsNodes()
      .isNotEmpty()

  private fun cutTop(item: Int) = align(item, topEdge())

  private fun cutBottom(item: Int) = align(item, bottomEdge())

  /** Scrolls until the middle of the heading of [item] is at [y]. */
  private fun align(item: Int, y: Int) {
    scrollTo(scroll.value + headingMiddle(item) - y)
    assertEquals(y.toFloat(), headingMiddle(item).toFloat(), 1f, "setup: the heading is there")
  }

  /** Bounds in root are clipped to the viewport, so the middle is taken from the whole node. */
  private fun headingMiddle(item: Int): Int {
    val node =
      compose
        .onNodeWithTag("$RUN_PLAN_HEADING_TAG:$item", useUnmergedTree = true)
        .fetchSemanticsNode()
    return (node.positionInRoot.y + node.size.height / 2f).roundToInt()
  }

  private fun tapHeading(item: Int) {
    compose.onNodeWithTag("$RUN_PLAN_HEADING_TAG:$item").performTouchInput { click(center) }
    compose.waitForIdle()
  }

  private fun topEdge(): Int = px(STATUS_BAR)

  /** The viewport can end above the controls: the space for a taller control is kept. */
  private fun bottomEdge(): Int =
    compose.onNodeWithTag(RUN_SCROLL_VIEW_TAG).fetchSemanticsNode().boundsInRoot.bottom.roundToInt()

  private fun scrollTo(value: Int) {
    runBlocking { scroll.scrollTo(value) }
    compose.waitForIdle()
  }

  private fun change(action: () -> Unit) {
    compose.runOnIdle(action)
    compose.waitForIdle()
  }

  private fun show() {
    compose.setContent { Screen() }
    compose.waitForIdle()
  }

  @Composable
  private fun Screen() {
    val insets =
      WindowInsetsCompat.Builder()
        .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, px(STATUS_BAR), 0, 0))
        .setInsets(
          WindowInsetsCompat.Type.navigationBars(),
          Insets.of(0, 0, 0, px(NAVIGATION_BAR)),
        )
        .build()
    // The override hosts the screen in a view with a saved state of its own, out of reach of
    // StateRestorationTester: hand the outer one through.
    val savedState = LocalSaveableStateRegistry.current
    DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(insets)) {
      CompositionLocalProvider(LocalSaveableStateRegistry provides savedState) {
        AppTheme(theme) {
          val height = windowHeight
          Box(if (height == null) Modifier.fillMaxSize() else Modifier.height(height)) {
            if (visible) RunScreen()
          }
        }
      }
    }
  }

  @Composable
  private fun RunScreen() {
    val position = rememberScrollState()
    scroll = position
    WorkoutRunScreenContent(
      run,
      onStartPause = {},
      onNextBlock = {},
      onRoundTap = {},
      onFinish = {},
      onItemClick = {},
      onAdjust = {},
      onRest = { rests++ },
      scrollState = position,
      logContent = { RunPlanList(run.block.items, onPositionClick = { opened += it }) },
    )
  }

  /** The override of the insets can add a root of its own; the last one holds the screen. */
  private fun capture(): Bitmap =
    compose.onAllNodes(isRoot()).onLast().captureToImage().asAndroidBitmap()

  private fun px(dp: Int): Int = with(compose.density) { dp.dp.roundToPx() }

  private fun delta(first: Int, second: Int): Int =
    listOf(16, 8, 0).maxOf { shift ->
      abs((first shr shift and 0xFF) - (second shr shift and 0xFF))
    }

  private companion object {
    const val ITEMS = 8
    const val TOP_ITEM = 3
    const val BOTTOM_ITEM = 5
    const val FRAMES = 12

    fun planned(state: RunUiState): RunUiState {
      val items = List(ITEMS) { sampleBlock().items[0].copy(index = it, name = "Exercise $it") }
      return state.copy(block = state.block.copy(items = items))
    }

    /** One exercise with one set. */
    fun short(): RunUiState {
      val state = sampleRunState(withTimer = false)
      val item = sampleBlock().items[0]
      val single = item.copy(item = item.item.copy(sets = 1))
      return state.copy(block = state.block.copy(items = listOf(single)))
    }
  }
}
