package com.nullnumber1.aifit.features.summary.acceptance

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.features.summary.DebriefUiState
import com.nullnumber1.aifit.features.summary.SummaryReducer.Event
import com.nullnumber1.aifit.features.summary.SummaryTags
import com.nullnumber1.aifit.features.summary.vm.KEY_HOW_IT_WENT
import com.nullnumber1.aifit.features.summary.vm.SummaryRoute
import kotlin.test.assertIs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Acceptance tests of #702: "How it went" in the summary. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class TextLimitHowItWentAcceptanceTest : RestoredTextLimitRules() {
  private val appScope = CoroutineScope(Dispatchers.Unconfined)
  private var savedState = SavedStateHandle()
  private var debrief: NoteDebrief? = null

  override val kept: String
    get() = checkNotNull(debrief).ready.summary.howItWent

  @After
  fun tearDown() {
    appScope.cancel()
  }

  override fun prepare(text: String) {
    restart()
    checkNotNull(debrief).editNote(text)
  }

  override fun restore(text: String) {
    savedState = SavedStateHandle(mapOf(KEY_HOW_IT_WENT to text))
    restart()
  }

  /** The summary takes changes only after the workout was read. */
  override fun restart() {
    debrief = NoteDebrief(appScope, savedState = savedState)
    compose.waitForIdle()
  }

  @Composable
  override fun Screen() {
    SummaryRoute(checkNotNull(debrief).viewModel, onDone = {})
  }

  override fun field(): SemanticsNodeInteraction =
    compose.onNode(hasSetTextAction()).performScrollTo()
}

/** Acceptance tests of #702: the answer to a question of the debrief. It is not in saved state. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class TextLimitDebriefAnswerAcceptanceTest : TextLimitRules() {
  private val appScope = CoroutineScope(Dispatchers.Unconfined)
  private val debrief by lazy { NoteDebrief(appScope, question("Synthetic question?")) }

  override val kept: String
    get() = assertIs<DebriefUiState.Question>(debrief.phase).answer

  @After
  fun tearDown() {
    appScope.cancel()
  }

  override fun prepare(text: String) {
    val viewModel = debrief.viewModel
    compose.waitForIdle()
    debrief.describe()
    compose.waitForIdle()
    assertIs<DebriefUiState.Question>(debrief.phase, "setup: no question")
    viewModel.onEvent(Event.DebriefAnswerChanged(text))
  }

  @Composable
  override fun Screen() {
    SummaryRoute(debrief.viewModel, onDone = {})
  }

  override fun field(): SemanticsNodeInteraction =
    compose
      .onNode(hasTestTag(SummaryTags.DEBRIEF_QUESTION_ANSWER) and hasSetTextAction())
      .performScrollTo()
}
