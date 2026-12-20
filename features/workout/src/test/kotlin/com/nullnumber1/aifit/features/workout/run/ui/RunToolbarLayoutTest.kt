package com.nullnumber1.aifit.features.workout.run.ui

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Item 1 and item 2 of the run controls audit: spacing and no clipped action labels. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunToolbarLayoutTest {
  @get:Rule val compose = createComposeRule()
  private var measurer: TextMeasurer? = null

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `en actions keep the minimum gap`() = checkGaps()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `ru actions keep the minimum gap`() = checkGaps()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `en large actions keep the minimum gap`() = checkGaps()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `ru large actions keep the minimum gap`() = checkGaps()

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `en narrow large actions move to overflow instead of clipping`() = checkUnclipped()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `ru narrow large actions move to overflow instead of clipping`() = checkUnclipped()

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `en narrow large overflow hides early finish first`() = checkEarlyFinishInMenu()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `ru narrow large overflow hides early finish first`() = checkEarlyFinishInMenu()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `en large overflow hides early finish first`() = checkEarlyFinishInMenu()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `ru large overflow hides early finish first`() = checkEarlyFinishInMenu()

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `en narrow large last block keeps finish workout on the bar`() = checkFinishWorkoutOnBar()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `ru narrow large last block keeps finish workout on the bar`() = checkFinishWorkoutOnBar()

  @Test
  @Config(sdk = [35], qualifiers = "en-rXA-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `en-XA narrow large last block keeps finish workout on the bar`() = checkFinishWorkoutOnBar()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `en large last block keeps finish workout on the bar`() = checkFinishWorkoutOnBar()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `ru large last block keeps finish workout on the bar`() = checkFinishWorkoutOnBar()

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `en narrow large overflow button keeps its touch target`() = checkOverflowTarget {
    largestActions()
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `en narrow large last block overflow button keeps its touch target`() = checkOverflowTarget {
    lastBlockWithRounds()
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `en large overflow button keeps its touch target`() = checkOverflowTarget { largestActions() }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `en large last block overflow button keeps its touch target`() = checkOverflowTarget {
    lastBlockWithRounds()
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `ru narrow large overflow button keeps its touch target`() = checkOverflowTarget {
    largestActions()
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `ru narrow large last block overflow button keeps its touch target`() = checkOverflowTarget {
    lastBlockWithRounds()
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `ru large overflow button keeps its touch target`() = checkOverflowTarget { largestActions() }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `ru large last block overflow button keeps its touch target`() = checkOverflowTarget {
    lastBlockWithRounds()
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h450dp-xxhdpi")
  fun `en compact toolbar actions share the rest button row`() = checkCompactRow()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h450dp-xxhdpi")
  fun `ru compact toolbar actions share the rest button row`() = checkCompactRow()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h450dp-xxhdpi", fontScale = 2f)
  fun `en large compact toolbar actions share the rest button row`() = checkCompactRow()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h450dp-xxhdpi", fontScale = 2f)
  fun `ru large compact toolbar actions share the rest button row`() = checkCompactRow()

  /**
   * In a short window the Rest control and every visible toolbar action (including the Next block
   * button, tagged as a regular toolbar action) share one centered row above the navigation inset.
   */
  private fun checkCompactRow() {
    compose.setContent {
      DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(navigationBars())) {
        AppTheme {
          WorkoutRunScreenContent(
            sampleRunState(withTimer = false),
            {},
            {},
            {},
            {},
            {},
            {},
            logContent = { RunPlanList(sampleBlock().items) },
          )
        }
      }
    }
    compose.waitForIdle()
    val rest =
      compose
        .onNodeWithTag(RUN_REST_BUTTON_TAG, useUnmergedTree = true)
        .fetchSemanticsNode()
        .boundsInRoot
    // Next block carries RUN_TOOLBAR_ACTION_TAG; the other two are present only in some states.
    val actions =
      listOf(RUN_TOOLBAR_ACTION_TAG, RUN_START_PAUSE_TAG, RUN_TOOLBAR_OVERFLOW_TAG)
        .flatMap { tag ->
          compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes()
        }
        .map { it.boundsInRoot }
    assertTrue(actions.isNotEmpty(), "no visible toolbar action nodes")
    val tolerance = with(compose.density) { 1.dp.toPx() }
    val safeBottom =
      compose
        .onNodeWithTag(RUN_BOTTOM_CONTROLS_TAG, useUnmergedTree = true)
        .fetchSemanticsNode()
        .boundsInRoot
        .bottom - with(compose.density) { NAVIGATION_BAR.dp.toPx() }
    assertTrue(
      rest.bottom <= safeBottom + tolerance,
      "Rest button $rest enters the navigation bar, safe bottom $safeBottom",
    )
    val restCenter = (rest.top + rest.bottom) / 2f
    actions.forEachIndexed { index, bounds ->
      val center = (bounds.top + bounds.bottom) / 2f
      assertTrue(
        abs(center - restCenter) <= tolerance,
        "action $index center $center does not match the Rest center $restCenter",
      )
      assertTrue(
        bounds.bottom <= safeBottom + tolerance,
        "action $index $bounds enters the navigation bar, safe bottom $safeBottom",
      )
    }
  }

  private fun navigationBars(): WindowInsetsCompat {
    val bottom = with(compose.density) { NAVIGATION_BAR.dp.toPx().roundToInt() }
    return WindowInsetsCompat.Builder()
      .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, bottom))
      .build()
  }

  /** Whenever an action is in the menu, the menu button keeps a full target inside the toolbar. */
  private fun checkOverflowTarget(state: () -> RunUiState) {
    render(state)
    val buttons = compose.onAllNodesWithTag(RUN_TOOLBAR_OVERFLOW_TAG).fetchSemanticsNodes()
    if (buttons.isEmpty()) return
    val button = buttons.single().boundsInRoot
    val toolbar = compose.onNodeWithTag(RUN_TOOLBAR_SURFACE_TAG).fetchSemanticsNode().boundsInRoot
    val target = with(compose.density) { AppTheme.sizes.touchTarget.toPx() }
    assertTrue(button.width >= target - 1f, "overflow button is ${button.width} px wide")
    assertTrue(button.height >= target - 1f, "overflow button is ${button.height} px tall")
    assertTrue(
      button.left >= toolbar.left - 1f &&
        button.right <= toolbar.right + 1f &&
        button.top >= toolbar.top - 1f &&
        button.bottom <= toolbar.bottom + 1f,
      "overflow button $button is outside the toolbar $toolbar",
    )
    compose.onAllNodesWithTag(RUN_TOOLBAR_ACTION_TAG).fetchSemanticsNodes().forEach {
      assertTrue(
        it.boundsInRoot.right <= button.left + 1f || it.boundsInRoot.left >= button.right - 1f,
        "an action overlaps the overflow button",
      )
    }
  }

  private fun checkGaps() {
    render()
    // Button bounds, not text bounds: padding inside a button must not hide overlapping controls.
    val bounds =
      compose
        .onAllNodesWithTag(RUN_TOOLBAR_ACTION_TAG)
        .fetchSemanticsNodes()
        .map { it.boundsInRoot }
        .toMutableList()
    bounds += compose.onNodeWithTag(RUN_START_PAUSE_TAG).fetchSemanticsNode().boundsInRoot
    assertTrue(bounds.size >= 2, "fewer than two adjacent run controls")
    bounds.sortBy { it.left }
    val minGap = with(compose.density) { AppTheme.spacing.xs.toPx() }
    for (index in 1 until bounds.size) {
      val gap = bounds[index].left - bounds[index - 1].right
      assertTrue(gap >= minGap - 1f, "controls $index are closer than spacing.xs: $gap px")
      assertTrue(gap >= -1f, "controls $index overlap")
    }
  }

  private fun checkUnclipped() {
    render()
    val hidden = mutableListOf<String>()
    secondaryLabels().forEach { text ->
      if (compose.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty()) hidden += text
      else assertUnclipped(text)
    }
    assertTrue(hidden.size < secondaryLabels().size, "every secondary action is in the menu")
    if (hidden.isNotEmpty()) {
      compose.onNodeWithTag(RUN_TOOLBAR_OVERFLOW_TAG).performClick()
      hidden.forEach { compose.onNodeWithText(it).assertExists() }
    }
  }

  private fun checkEarlyFinishInMenu() {
    render()
    val earlyFinish = label(R.string.run_finish)
    assertTrue(
      compose.onAllNodesWithText(earlyFinish).fetchSemanticsNodes().isEmpty(),
      "early finish must be the first action in the menu",
    )
    compose.onNodeWithTag(RUN_TOOLBAR_OVERFLOW_TAG).performClick()
    compose.onAllNodesWithTag(RUN_TOOLBAR_OVERFLOW_ITEM_TAG)[0].assert(hasText(earlyFinish))
  }

  /** At extreme fonts the mandatory finish label wraps instead of disappearing into the menu. */
  private fun checkFinishWorkoutOnBar() {
    render { lastBlockWithRounds() }
    val text = label(R.string.run_finish_workout)
    val button = compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot
    val textNode = compose.onNodeWithText(text, useUnmergedTree = true)
    val textBounds = textNode.fetchSemanticsNode().boundsInRoot
    val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
    assertTrue(button.left >= root.left && button.right <= root.right, "$text is off screen")
    assertTrue(
      textBounds.left >= button.left - 1f && textBounds.right <= button.right + 1f,
      "$text is wider than its button",
    )
    assertTrue(
      textBounds.top >= button.top - 1f && textBounds.bottom <= button.bottom + 1f,
      "$text is taller than its button",
    )
    val layout = textLayout(textNode)
    assertEquals(text, layout.layoutInput.text.toString())
    // The label wraps to as many whole-word lines as it needs: the contract is that nothing is
    // cut, not that it fits a fixed number of lines. hasVisualOverflow is not used: the paragraph
    // is laid out at the full constraint width while the node shrinks to its widest line, so
    // didOverflowWidth is true for a single line that fits (paragraph 609 px, node 520 px at
    // 411 dp and font scale 2). The checks below compare the real lines with the node instead.
    assertFalse(
      layout.multiParagraph.didExceedMaxLines,
      "$text is cut after ${layout.lineCount} lines",
    )
    val last = layout.lineCount - 1
    assertEquals(text.length, layout.getLineEnd(last), "$text is cut in its last line")
    // 1 px covers rounding: the node size is the line extent rounded up to whole pixels.
    for (line in 0..last) {
      assertTrue(
        layout.getLineLeft(line) >= -1f && layout.getLineRight(line) <= layout.size.width + 1f,
        "$text line $line is cut horizontally: ${layout.getLineLeft(line)}..." +
          "${layout.getLineRight(line)} px in ${layout.size.width} px",
      )
    }
    assertTrue(
      layout.getLineTop(0) >= -1f && layout.getLineBottom(last) <= layout.size.height + 1f,
      "$text is cut vertically: lines ${layout.getLineTop(0)}..${layout.getLineBottom(last)} px " +
        "in ${layout.size.height} px",
    )
  }

  private fun assertUnclipped(text: String) {
    val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
    val node = compose.onNodeWithText(text)
    val bounds = node.fetchSemanticsNode().boundsInRoot
    assertTrue(bounds.left >= root.left && bounds.right <= root.right, "$text is off screen")
    val layout = textLayout(node)
    val naturalWidth =
      checkNotNull(measurer).measure(AnnotatedString(text), layout.layoutInput.style).size.width
    assertTrue(
      naturalWidth <= layout.layoutInput.constraints.maxWidth + 1f,
      "$text is clipped: needs $naturalWidth px, has ${layout.layoutInput.constraints.maxWidth} px",
    )
    assertEquals(1, layout.lineCount, "$text wraps")
  }

  @Test
  fun `add round keeps its slot between ready and running`() {
    val amrap = sampleAmrapState().copy(canFinishEarly = false)
    var current = amrap.copy(timer = amrap.timer!!.copy(phase = RunPhase.Ready), roundsCounted = 0)
    render { current }
    val addRound = label(R.string.run_add_round)
    val ready = compose.onNodeWithText(addRound).fetchSemanticsNode()
    current = amrap
    compose.waitForIdle()
    val running = compose.onNodeWithText(addRound).fetchSemanticsNode()

    assertEquals(ready.size.width, running.size.width)
    assertEquals(ready.positionInRoot, running.positionInRoot)
  }

  private fun render(state: () -> RunUiState = { largestActions() }) {
    compose.setContent {
      AppTheme {
        measurer = rememberTextMeasurer()
        Surface {
          RunToolbar(
            state = state(),
            onStartPause = {},
            onNextBlock = {},
            onRoundTap = {},
            onFinish = {},
          )
        }
      }
    }
    compose.waitForIdle()
  }

  /** Start/pause, add round, early finish and next block: the largest action set. */
  private fun largestActions(): RunUiState =
    sampleAmrapState().copy(canCountRounds = true, canFinishEarly = true, isLastBlock = false)

  /** The last block with round counting: add round and finish workout are the only actions. */
  private fun lastBlockWithRounds(): RunUiState =
    sampleAmrapState().copy(canCountRounds = true, canFinishEarly = true, isLastBlock = true)

  private fun secondaryLabels(): List<String> =
    listOf(
      label(R.string.run_add_round),
      label(R.string.run_finish),
      label(R.string.run_next_block),
    )

  private fun textLayout(node: SemanticsNodeInteraction): TextLayoutResult {
    val results = mutableListOf<TextLayoutResult>()
    val laidOut =
      node.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
    assertEquals(true, laidOut)
    return results.single()
  }

  private fun label(resId: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId)
}

private const val NAVIGATION_BAR = 24
