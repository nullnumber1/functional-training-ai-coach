package com.nullnumber1.aifit.features.summary.acceptance

import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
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

/** Acceptance test of #626, break scenario 1, on the connected screen. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class DebriefNoteScreenAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val appScope = CoroutineScope(Dispatchers.Unconfined)

  @After
  fun tearDown() {
    appScope.cancel()
  }

  @Test
  fun `a note edited before the app went to the background is sent by Retry`() {
    val debrief = NoteDebrief(appScope, offline, noQuestion)
    val screen = compose.runOnUiThread { ScreenLifecycle() }
    compose.setContent {
      CompositionLocalProvider(LocalLifecycleOwner provides screen) {
        AppTheme { Surface { SummaryRoute(debrief.viewModel, onDone = {}) } }
      }
    }
    compose.waitForIdle()
    compose.runOnIdle { debrief.describe() }
    compose.waitForIdle()

    compose
      .onNode(hasSetTextAction() and hasText(OLD_NOTE))
      .performScrollTo()
      .performTextReplacement(NEW_NOTE)
    compose.runOnIdle { screen.lifecycle.currentState = Lifecycle.State.CREATED }
    compose.waitForIdle()
    compose.runOnIdle { screen.lifecycle.currentState = Lifecycle.State.RESUMED }
    compose.waitForIdle()

    compose.onNode(hasSetTextAction() and hasText(NEW_NOTE)).performScrollTo().assertIsDisplayed()
    compose.onNodeWithTag(SummaryTags.DEBRIEF_ERROR_RETRY).performScrollTo().performClick()
    compose.waitForIdle()

    assertEquals(NEW_NOTE, debrief.request(1).text)
  }
}

private class ScreenLifecycle : LifecycleOwner {
  override val lifecycle = LifecycleRegistry(this)

  init {
    lifecycle.currentState = Lifecycle.State.RESUMED
  }
}
