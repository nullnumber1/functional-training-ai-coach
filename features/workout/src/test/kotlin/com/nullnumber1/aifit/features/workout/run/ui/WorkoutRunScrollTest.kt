package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.math.roundToInt
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val STATUS_BAR_DP = 48

/** The floating bottom controls must never cover the last planned set, at any font scale. */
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
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `last set stays clear of the rest bar at double font scale`() =
    checkLastSetClear(sampleRestState(), REST_BAR_TAG)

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
            sampleRunState().withPlan(),
            {},
            {},
            {},
            {},
            {},
            {},
            scrollState = scrollState,
            logContent = { RunPlanList(planItems()) },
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

  private fun checkLastSetClear(
    state: RunUiState = sampleRunState(),
    bottomTag: String = RUN_TOOLBAR_TAG,
  ) {
    val scrollState = ScrollState(0)
    compose.setContent {
      AppTheme {
        WorkoutRunScreenContent(
          state.withPlan(),
          {},
          {},
          {},
          {},
          {},
          {},
          scrollState = scrollState,
          logContent = { RunPlanList(planItems()) },
        )
      }
    }
    compose.waitForIdle()
    check(scrollState.maxValue > 0) {
      "the plan list fits the screen, so the scroll check is vacuous"
    }
    runBlocking { scrollState.scrollTo(scrollState.maxValue) }
    compose.waitForIdle()

    val lastRow =
      compose
        .onAllNodesWithTag(lastSetTag(), useUnmergedTree = true)[0]
        .fetchSemanticsNode()
        .boundsInRoot
    val bottomTop = compose.onNodeWithTag(bottomTag).fetchSemanticsNode().boundsInRoot.top
    val clearance = bottomTop - lastRow.bottom
    assertTrue(
      clearance >= with(compose.density) { AppTheme.spacing.l.toPx() },
      "last set bottom ${lastRow.bottom}, bottom area top $bottomTop",
    )
  }

  private fun RunUiState.withPlan() = copy(block = block.copy(items = planItems()))

  private fun planItems() =
    (0 until 4).flatMap { position ->
      sampleBlock().items.mapIndexed { offset, item ->
        item.copy(index = position * 2 + offset, name = "Exercise ${position * 2 + offset + 1}")
      }
    }

  private fun lastSetTag(): String {
    val last = planItems().last()
    return "$RUN_PLAN_SET_TAG:${last.index}:${checkNotNull(last.item.sets) - 1}"
  }
}
