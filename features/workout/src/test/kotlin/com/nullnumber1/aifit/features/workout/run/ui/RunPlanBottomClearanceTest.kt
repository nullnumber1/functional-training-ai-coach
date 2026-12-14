package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The last planned set and the Rest control stay above the bottom toolbar at both font scales. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunPlanBottomClearanceTest {
  @get:Rule val compose = createComposeRule()

  @Test fun `last set clears the bottom controls`() = assertClearance()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `last set clears the bottom controls at double font`() = assertClearance()

  private fun assertClearance() {
    var scroll: ScrollState? = null
    compose.setContent {
      val state = rememberScrollState()
      scroll = state
      AppTheme {
        WorkoutRunScreenContent(
          sampleRunState(withTimer = false),
          {},
          {},
          {},
          {},
          {},
          {},
          logContent = {
            RunPlanList(sampleBlock().items.map { it.copy(item = it.item.copy(restSec = 90)) })
          },
          scrollState = state,
        )
      }
    }
    compose.waitForIdle()
    val scrollState = checkNotNull(scroll)
    repeat(20) {
      if (scrollState.value >= scrollState.maxValue) return@repeat
      compose.onNode(hasScrollAction()).performTouchInput { swipeUp() }
      compose.waitForIdle()
    }
    check(scrollState.value >= scrollState.maxValue) { "the plan list did not reach its end" }

    val lastSet =
      compose
        .onAllNodesWithTag("$RUN_PLAN_SET_TAG:1:2", useUnmergedTree = true)[0]
        .fetchSemanticsNode()
        .boundsInRoot
    val rest = compose.onNodeWithTag(RUN_REST_BUTTON_TAG).fetchSemanticsNode().boundsInRoot
    val toolbar = compose.onNodeWithTag(RUN_TOOLBAR_TAG).fetchSemanticsNode().boundsInRoot
    assertTrue(
      lastSet.bottom <= rest.top,
      "last set ends at ${lastSet.bottom}, Rest starts at ${rest.top}",
    )
    assertTrue(
      rest.bottom <= toolbar.top,
      "Rest ends at ${rest.bottom}, toolbar starts at ${toolbar.top}",
    )
  }
}
