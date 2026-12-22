package com.nullnumber1.aifit.features.summary.acceptance

import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.summary.SummaryTags
import com.nullnumber1.aifit.features.summary.vm.SummaryRoute
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Acceptance tests of #664 on the connected screen: what the user sees after a tap on Continue and
 * on Retry, with a provider that answers only when the test lets it.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h914dp-xxhdpi")
class ContinueFeedbackAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val appScope = CoroutineScope(Dispatchers.Unconfined)

  @After
  fun tearDown() {
    appScope.cancel()
  }

  /** The keyboard belongs to the focused field, so no focused field means no keyboard. */
  @Test
  fun `Continue takes the focus away from the note`() {
    show(IntoViewDebrief(appScope, INTO_VIEW_FACTS))
    val note = compose.onNode(hasSetTextAction())
    note.performScrollTo().performClick()
    note.assertIsFocused()

    compose.onNodeWithTag(SummaryTags.PINNED).performClick()
    compose.waitForIdle()

    compose.loadingIndicator().assertExists()
    compose.onAllNodes(hasSetTextAction().and(isFocused())).assertCountEquals(0)
  }

  @Test
  fun `a failed request shows Retry and Retry shows the loading again`() {
    val debrief = IntoViewDebrief(appScope, null, INTO_VIEW_FACTS)
    show(debrief)
    compose.onNodeWithTag(SummaryTags.PINNED).performClick()
    compose.waitForIdle()
    compose.scrollSummaryTo(0f)

    compose.runOnIdle { debrief.provider.release() }
    val retry = compose.onNodeWithTag(SummaryTags.DEBRIEF_ERROR_RETRY)
    compose.assertInView("Retry", retry)

    retry.performClick()
    compose.assertInView("the loading indicator", compose.loadingIndicator())
    assertEquals(2, debrief.provider.requests)
  }

  @Test
  fun `two taps on Continue start one request and one scroll`() {
    val debrief = IntoViewDebrief(appScope, INTO_VIEW_FACTS, INTO_VIEW_FACTS)
    show(debrief)

    tapContinueTwice()

    assertEquals(1, debrief.provider.requests)
    compose.assertInView("the loading indicator", compose.loadingIndicator())
    // The user goes back to the top: a second scroll would take the screen down again.
    compose.scrollSummaryTo(0f)
    compose.mainClock.advanceTimeBy(5_000)
    compose.waitForIdle()
    assertEquals(0f, compose.scrollPosition(), absoluteTolerance = 1f)
    assertEquals(1, debrief.provider.requests)
  }

  @Test
  fun `Summary opened again after Back starts at the top before Continue`() {
    var opened by mutableStateOf<IntoViewDebrief?>(IntoViewDebrief(appScope, INTO_VIEW_FACTS))
    compose.setContent {
      AppTheme { Surface { opened?.let { SummaryRoute(it.viewModel, onDone = {}) } } }
    }
    compose.runOnIdle { opened?.describe() }
    compose.waitForIdle()
    compose.onNodeWithTag(SummaryTags.PINNED).performClick()
    compose.waitForIdle()

    compose.runOnIdle { opened = null }
    compose.waitForIdle()
    val again = IntoViewDebrief(appScope, INTO_VIEW_FACTS)
    compose.runOnIdle { opened = again }
    compose.waitForIdle()

    assertEquals(0f, compose.scrollPosition(), absoluteTolerance = 1f)
    compose.onNodeWithTag(SummaryTags.PINNED).assertIsDisplayed()
    assertEquals(0, again.provider.requests)
  }

  @Test
  fun `after process death Continue is at hand and brings the loading into view`() {
    val killed = IntoViewDebrief(appScope, INTO_VIEW_FACTS)
    // Not a snapshot state: the new process gets the new ViewModel together with the saved state.
    var current = killed
    val restoration = StateRestorationTester(compose)
    restoration.setContent {
      AppTheme { Surface { SummaryRoute(current.viewModel, onDone = {}) } }
    }
    compose.runOnIdle { killed.describe() }
    compose.waitForIdle()
    compose.onNodeWithTag(SummaryTags.PINNED).performClick()
    compose.waitForIdle()

    val restored = IntoViewDebrief(appScope, INTO_VIEW_FACTS, savedState = killed.savedState)
    current = restored
    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()
    assertEquals(0, restored.provider.requests)
    compose.onNodeWithTag(SummaryTags.PINNED).assertIsDisplayed().assertIsEnabled()

    compose.scrollSummaryTo(0f)
    compose.onNodeWithTag(SummaryTags.PINNED).performClick()
    compose.assertInView("the loading indicator", compose.loadingIndicator())
    assertEquals(1, restored.provider.requests)
  }

  private fun show(debrief: IntoViewDebrief) {
    compose.setContent { AppTheme { Surface { SummaryRoute(debrief.viewModel, onDone = {}) } } }
    compose.waitForIdle()
    compose.runOnIdle { debrief.describe() }
    compose.waitForIdle()
    assertEquals(0f, compose.scrollPosition(), absoluteTolerance = 1f)
  }

  /** Both taps land before the screen can react to the first one. */
  private fun tapContinueTwice() {
    val node = compose.onNodeWithTag(SummaryTags.PINNED).fetchSemanticsNode()
    val tap = checkNotNull(node.config[SemanticsActions.OnClick].action)
    compose.runOnUiThread { listOf(tap(), tap()) }
    compose.waitForIdle()
  }
}
