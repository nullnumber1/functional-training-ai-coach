package com.nullnumber1.aifit.features.summary

import androidx.compose.material3.Surface
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The error actions fill equal halves while both labels fit and stack when either does not. */
@RunWith(AndroidJUnit4::class)
class DebriefErrorActionsTest {

  @get:Rule val compose = createComposeRule()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun labelsThatFitShareEqualHalves() {
    showError()
    val actions = bounds(SummaryTags.DEBRIEF_ERROR_ACTIONS)
    val retry = bounds(SummaryTags.DEBRIEF_ERROR_RETRY)
    val save = bounds(SummaryTags.DEBRIEF_ERROR_SAVE_WITHOUT)
    val half = (actions.width - with(compose.density) { AppTheme.spacing.s.toPx() }) / 2f
    assertEquals(half, retry.width, 1f)
    assertEquals(half, save.width, 1f)
    assertEquals(retry.top, save.top, 1f)
    assertTrue(save.left >= retry.right - 1f)
    assertTouchTargets(retry, save)
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w320dp-h891dp-xxhdpi", fontScale = 2f)
  fun longLabelsStackAtFullWidth() {
    showError()
    val actions = bounds(SummaryTags.DEBRIEF_ERROR_ACTIONS)
    val retry = bounds(SummaryTags.DEBRIEF_ERROR_RETRY)
    val save = bounds(SummaryTags.DEBRIEF_ERROR_SAVE_WITHOUT)
    assertEquals(actions.width, retry.width, 1f)
    assertEquals(actions.width, save.width, 1f)
    assertTrue(save.top >= retry.bottom - 1f)
    assertTouchTargets(retry, save)
  }

  private fun showError() {
    compose.setContent {
      AppTheme {
        Surface {
          DebriefSection(
            phase = SummaryLayoutFixtures.failed(),
            callbacks = noCallbacks,
            dictationButton = DictationButtonState.Idle,
            modelDownloadMb = null,
          )
        }
      }
    }
    compose.waitForIdle()
  }

  private fun bounds(tag: String): Rect =
    compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

  private fun assertTouchTargets(vararg buttons: Rect) {
    val minimum = with(compose.density) { AppTheme.sizes.touchTarget.toPx() }
    buttons.forEach { assertTrue(it.height >= minimum - 1f) }
  }

  private val noCallbacks =
    DebriefCallbacks({}, {}, {}, {}, { _, _ -> }, { _, _ -> }, {}, {}, {}, {})
}
