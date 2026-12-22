package com.nullnumber1.aifit.features.summary.acceptance

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ai.debrief.DebriefTurn
import com.nullnumber1.aifit.core.ai.debrief.MAX_FOLLOW_UPS
import com.nullnumber1.aifit.core.ai.usecase.DebriefExtraction
import com.nullnumber1.aifit.features.summary.DebriefUiState
import com.nullnumber1.aifit.features.summary.SummaryReducer.Event
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Acceptance tests of #626: every debrief request carries the note that is on the screen when it is
 * sent, together with the answered follow-up turns.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class DebriefNoteAcceptanceTest {
  private val dispatcher = StandardTestDispatcher()
  private val appScope = CoroutineScope(dispatcher)
  private val firstTurn = DebriefTurn("How many reps?", "Eight")

  @Before fun setUp() = Dispatchers.setMain(dispatcher)

  @After
  fun tearDown() {
    appScope.cancel()
    Dispatchers.resetMain()
  }

  @Test
  fun `Retry sends the edited note`() =
    runTest(dispatcher) {
      val debrief = started(offline, noQuestion)

      debrief.editNote(NEW_NOTE)
      debrief.viewModel.onEvent(Event.Retry)
      advanceUntilIdle()

      assertEquals(NEW_NOTE, debrief.request(1).text)
      assertEquals(2, debrief.requests)
    }

  @Test
  fun `a follow-up answer goes with the edited note and its question`() =
    runTest(dispatcher) {
      val debrief = started(question(firstTurn.question), noQuestion)

      debrief.editNote(NEW_NOTE)
      debrief.answer(firstTurn.answer)
      advanceUntilIdle()

      assertEquals(NEW_NOTE, debrief.request(1).text)
      assertEquals(listOf(firstTurn), debrief.request(1).turns)
    }

  @Test
  fun `Retry after a failed follow-up keeps the turns and takes the edited note`() =
    runTest(dispatcher) {
      val secondTurn = DebriefTurn("How much weight?", "60 kg")
      val debrief =
        started(question(firstTurn.question), question(secondTurn.question), offline, noQuestion)
      debrief.answer(firstTurn.answer)
      advanceUntilIdle()
      debrief.answer(secondTurn.answer)
      advanceUntilIdle()

      debrief.editNote(NEW_NOTE)
      debrief.viewModel.onEvent(Event.Retry)
      advanceUntilIdle()

      assertEquals(listOf(firstTurn, secondTurn), debrief.request(3).turns)
      assertEquals(NEW_NOTE, debrief.request(3).text)
    }

  @Test
  fun `Retry does not use up a follow-up`() =
    runTest(dispatcher) {
      val questions = List(MAX_FOLLOW_UPS) { "Question ${it + 1}?" }
      val script = questions.map(::question).toMutableList()
      // The answer to the first question fails once; the retry then brings the second question.
      script.add(1, offline)
      val debrief = started(*script.toTypedArray(), noQuestion)

      questions.forEachIndexed { index, text ->
        assertEquals(text, assertIs<DebriefUiState.Question>(debrief.phase).text)
        debrief.answer("Answer ${index + 1}")
        advanceUntilIdle()
        if (index == 0) {
          debrief.viewModel.onEvent(Event.Retry)
          advanceUntilIdle()
        }
      }

      assertIs<DebriefUiState.Review>(debrief.phase)
      assertEquals(
        questions.mapIndexed { index, text -> DebriefTurn(text, "Answer ${index + 1}") },
        debrief.request(debrief.requests - 1).turns,
      )
    }

  @Test
  fun `Retry without an edit sends the same exchange`() =
    runTest(dispatcher) {
      val debrief = started(question(firstTurn.question), offline, noQuestion)
      debrief.answer(firstTurn.answer)
      advanceUntilIdle()

      debrief.viewModel.onEvent(Event.Retry)
      advanceUntilIdle()

      assertEquals(debrief.request(1), debrief.request(2))
      assertEquals(OLD_NOTE, debrief.request(2).text)
      assertEquals(listOf(firstTurn), debrief.request(2).turns)
    }

  @Test
  fun `the saved note is the note of the request behind the reviewed facts`() =
    runTest(dispatcher) {
      val debrief = started(offline, noQuestion)
      debrief.editNote(NEW_NOTE)
      debrief.viewModel.onEvent(Event.Retry)
      advanceUntilIdle()
      assertIs<DebriefUiState.Review>(debrief.phase)

      debrief.viewModel.onEvent(Event.Save)
      advanceUntilIdle()

      assertEquals(listOf<String?>(NEW_NOTE), debrief.feedback.map { it.howItWent })
      assertEquals(NEW_NOTE, debrief.request(1).text)
    }

  @Test
  fun `process death after the edit restores the edited note and Continue sends it`() =
    runTest(dispatcher) {
      val savedState = SavedStateHandle()
      val killed = started(offline, savedState = savedState)
      killed.editNote(NEW_NOTE)
      advanceUntilIdle()

      val restored = NoteDebrief(appScope, noQuestion, savedState = savedState)
      advanceUntilIdle()
      assertEquals(NEW_NOTE, restored.ready.summary.howItWent)
      restored.viewModel.onEvent(Event.Continue)
      advanceUntilIdle()

      assertEquals(NEW_NOTE, restored.request(0).text)
      assertEquals(emptyList(), restored.request(0).turns)
    }

  @Test
  fun `a Retry that fails again keeps the edited note and the turns for the next one`() =
    runTest(dispatcher) {
      val debrief = started(question(firstTurn.question), offline, offline, noQuestion)
      debrief.answer(firstTurn.answer)
      advanceUntilIdle()

      debrief.editNote(NEW_NOTE)
      repeat(2) {
        debrief.viewModel.onEvent(Event.Retry)
        advanceUntilIdle()
      }

      assertEquals(NEW_NOTE, debrief.ready.summary.howItWent)
      listOf(2, 3).forEach { index ->
        assertEquals(NEW_NOTE, debrief.request(index).text, "request ${index + 1}")
        assertEquals(listOf(firstTurn), debrief.request(index).turns, "request ${index + 1}")
      }
    }

  @Test
  fun `two Retry taps send one request`() =
    runTest(dispatcher) {
      val debrief = started(offline, noQuestion)
      val gate = CompletableDeferred<Unit>()
      debrief.gate = gate

      repeat(2) {
        debrief.viewModel.onEvent(Event.Retry)
        // Taps arrive on the main thread one after another; the first one has started its request.
        runCurrent()
      }
      gate.complete(Unit)
      advanceUntilIdle()

      assertEquals(2, debrief.requests)
      assertIs<DebriefUiState.Review>(debrief.phase)
    }

  @Test
  fun `two taps on Send start one request and add one turn`() =
    runTest(dispatcher) {
      val debrief = started(question(firstTurn.question), noQuestion)
      val gate = CompletableDeferred<Unit>()
      debrief.gate = gate

      debrief.answer(firstTurn.answer)
      runCurrent()
      debrief.viewModel.onEvent(Event.SendAnswer)
      runCurrent()
      gate.complete(Unit)
      advanceUntilIdle()

      assertEquals(2, debrief.requests)
      assertEquals(listOf(firstTurn), debrief.request(1).turns)
    }

  @Test
  fun `a cleared note is sent as an empty note and never as the old one`() =
    runTest(dispatcher) {
      val debrief = started(offline, noQuestion)

      debrief.editNote("")
      debrief.viewModel.onEvent(Event.Retry)
      advanceUntilIdle()

      assertEquals("", debrief.request(1).text)
    }

  /** Opens Summary, describes the workout with the old note and gets the first answer. */
  private fun TestScope.started(
    vararg answers: DebriefExtraction,
    savedState: SavedStateHandle = SavedStateHandle(),
  ): NoteDebrief {
    val debrief = NoteDebrief(appScope, *answers, savedState = savedState)
    advanceUntilIdle()
    debrief.describe()
    advanceUntilIdle()
    assertEquals(OLD_NOTE, debrief.request(0).text)
    return debrief
  }
}
