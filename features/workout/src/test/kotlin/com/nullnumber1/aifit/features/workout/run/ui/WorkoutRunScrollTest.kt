package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.log.SetLogTable
import com.nullnumber1.aifit.features.workout.log.SetRowUi
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val STATUS_BAR_DP = 48

/** The floating toolbar must never cover the end of the set table. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WorkoutRunScrollTest {

  @get:Rule val compose = createComposeRule()

  @Test fun `last set stays clear of the toolbar at the end of the scroll`() = checkLastSetClear()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `last set stays clear of the toolbar at double font scale`() = checkLastSetClear()

  @Test
  fun `last set stays clear of the rest bar while resting`() =
    checkLastSetClear(sampleRestState(), REST_BAR_TAG)

  @Test
  fun `tapping a middle set keeps its screen position when rest appears`() = checkMiddleSetStable()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `tapping a middle set keeps its screen position at double font scale`() =
    checkMiddleSetStable()

  /**
   * The run screen is full-bleed: its phase background may sit under the status bar, but scrolled
   * content must be clipped at the status bar bottom so exercise names and headers never overlap
   * the clock or the status icons. Compare the status bar strip before and after scrolling to
   * maximum: it must keep the plain background colour in both.
   */
  @Test
  fun `scrolled content is clipped below the status bar inset`() {
    val statusBarPx = with(compose.density) { STATUS_BAR_DP.dp.toPx().roundToInt() }
    val scrollState = ScrollState(0)
    compose.setContent {
      DeviceConfigurationOverride(
        DeviceConfigurationOverride.WindowInsets(
          WindowInsetsCompat.Builder()
            .setInsets(
              WindowInsetsCompat.Type.statusBars(),
              Insets.of(0, statusBarPx, 0, 0),
            )
            .build(),
        ),
      ) {
        AppTheme {
          WorkoutRunScreenContent(
            sampleRunState(),
            {},
            {},
            {},
            {},
            {},
            {},
            scrollState = scrollState,
            logContent = { SetLogTable(rows(), onTap = {}, onLongPress = {}) },
          )
        }
      }
    }
    compose.waitForIdle()
    val atTop = compose.onRoot().captureToImage().asAndroidBitmap()
    runBlocking { scrollState.scrollTo(scrollState.maxValue) }
    compose.waitForIdle()
    val scrolled = compose.onRoot().captureToImage().asAndroidBitmap()

    val differing =
      (0 until statusBarPx).flatMap { y ->
        (0 until scrolled.width step 8).filter { x ->
          atTop.getPixel(x, y) != scrolled.getPixel(x, y)
        }
      }
    assertTrue(
      differing.isEmpty(),
      "status bar strip changed on scroll at ${differing.take(8)} of $statusBarPx px",
    )
  }

  private fun checkMiddleSetStable() {
    var state by mutableStateOf(sampleRunState(withTimer = false))
    val scrollState = ScrollState(0)
    render({ state }, scrollState)
    compose.waitForIdle()
    val rows = compose.onAllNodes(setRow()).fetchSemanticsNodes()
    assertEquals(16, rows.size)
    val middle = rows.size / 2
    // Bring the middle row to the upper third of the viewport: the rest bar that appears below the
    // list shrinks the viewport from the bottom and must not be what hides the row.
    val rowY = compose.onAllNodes(setRow())[middle].fetchSemanticsNode().positionInRoot.y
    val viewport = compose.onRoot().fetchSemanticsNode().size.height
    val target = (rowY - viewport / 3f).roundToInt().coerceIn(0, scrollState.maxValue)
    runBlocking { scrollState.scrollTo(target) }
    compose.waitForIdle()
    val before = compose.onAllNodes(setRow())[middle].fetchSemanticsNode().boundsInRoot.top

    compose.onAllNodes(setRow())[middle].performClick()
    state = state.copy(timer = sampleRestState().timer)
    compose.waitForIdle()

    val tapped = compose.onAllNodes(setRow())[middle]
    val after = tapped.fetchSemanticsNode().boundsInRoot.top
    tapped.assertIsDisplayed()
    assertTrue(
      abs(after - before) <= with(compose.density) { 1.dp.toPx() },
      "set row moved ${after - before}px when rest appeared",
    )
  }

  private fun checkLastSetClear(
    state: RunUiState = sampleRunState(),
    bottomTag: String = RUN_TOOLBAR_TAG,
  ) {
    val scrollState = ScrollState(0)
    render({ state }, scrollState)
    compose.waitForIdle()
    compose.onNode(hasScrollAction()).performScrollToNode(hasText("Exercise 4"))
    runBlocking { scrollState.scrollTo(scrollState.maxValue) }
    compose.waitForIdle()

    val lastRow = compose.onAllNodes(setRow()).fetchSemanticsNodes().maxBy { it.boundsInRoot.top }
    val bottomTop = compose.onNodeWithTag(bottomTag).fetchSemanticsNode().boundsInRoot.top
    val clearance = bottomTop - lastRow.boundsInRoot.bottom
    assertTrue(
      clearance >= with(compose.density) { AppTheme.spacing.l.toPx() },
      "last set bottom ${lastRow.boundsInRoot.bottom}, bottom area top $bottomTop",
    )
  }

  private fun render(state: () -> RunUiState, scrollState: ScrollState) {
    compose.setContent {
      AppTheme {
        WorkoutRunScreenContent(
          state(),
          {},
          {},
          {},
          {},
          {},
          {},
          scrollState = scrollState,
          logContent = { SetLogTable(rows(), onTap = {}, onLongPress = {}) },
        )
      }
    }
  }

  private fun setRow() = SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)

  private fun rows() =
    (0 until 4).flatMap { item ->
      (0 until 4).map { set ->
        SetRowUi(item, set, "Exercise ${item + 1}", 60.0, 8, null, null, false)
      }
    }
}
