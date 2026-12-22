package com.nullnumber1.aifit.features.summary.acceptance

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.features.summary.DebriefUiState
import com.nullnumber1.aifit.features.summary.SummaryReducer.Event
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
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

private const val RUSSIAN_QUESTION = "Сколько было повторов?"
private const val SECOND_QUESTION = "And in the last set?"

/**
 * Acceptance tests of #668: every debrief request asks its question in the app language of the
 * moment it is sent, with the exercise names of that language.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class DebriefLanguageAcceptanceTest {
  private val dispatcher = StandardTestDispatcher()
  private val appScope = CoroutineScope(dispatcher)

  @Before fun setUp() = Dispatchers.setMain(dispatcher)

  @After
  fun tearDown() {
    appScope.cancel()
    Dispatchers.resetMain()
  }

  @Test
  fun `a change to English before Continue asks in English with English names`() =
    runTest(dispatcher) {
      val debrief = opened(TextLanguage.RU, ALL_FACTS)

      debrief.catalog.switchTo(TextLanguage.EN)
      advanceUntilIdle()
      debrief.viewModel.onEvent(Event.Continue)
      advanceUntilIdle()

      assertAsked(TextLanguage.EN, ENGLISH_NAME, debrief.provider.request(0))
    }

  @Test
  fun `a change to Russian before Continue asks in Russian with Russian names`() =
    runTest(dispatcher) {
      val debrief = opened(TextLanguage.EN, ALL_FACTS)

      debrief.catalog.switchTo(TextLanguage.RU)
      advanceUntilIdle()
      debrief.viewModel.onEvent(Event.Continue)
      advanceUntilIdle()

      assertAsked(TextLanguage.RU, RUSSIAN_NAME, debrief.provider.request(0))
    }

  @Test
  fun `a change while a question waits applies to the next request and keeps the turns`() =
    runTest(dispatcher) {
      val debrief = opened(TextLanguage.RU, asksAboutReps(RUSSIAN_QUESTION), ALL_FACTS)
      debrief.viewModel.onEvent(Event.Continue)
      advanceUntilIdle()
      assertAsked(TextLanguage.RU, RUSSIAN_NAME, debrief.provider.request(0))

      debrief.catalog.switchTo(TextLanguage.EN)
      advanceUntilIdle()
      debrief.answer("Eight")
      advanceUntilIdle()

      val next = debrief.provider.request(1)
      assertAsked(TextLanguage.EN, ENGLISH_NAME, next)
      assertTrue(LANGUAGE_NOTE in next, "the note is lost")
      assertTrue(RUSSIAN_QUESTION in next, "the earlier question is lost")
      assertTrue("Eight" in next, "the earlier answer is lost")
    }

  @Test
  fun `every later request follows the language of its own moment`() =
    runTest(dispatcher) {
      val debrief =
        opened(
          TextLanguage.RU,
          asksAboutReps(RUSSIAN_QUESTION),
          asksAboutReps(SECOND_QUESTION),
          ALL_FACTS,
        )
      debrief.viewModel.onEvent(Event.Continue)
      advanceUntilIdle()
      debrief.catalog.switchTo(TextLanguage.EN)
      advanceUntilIdle()
      debrief.answer("Eight")
      advanceUntilIdle()
      debrief.catalog.switchTo(TextLanguage.RU)
      advanceUntilIdle()
      debrief.answer("Six")
      advanceUntilIdle()

      assertAsked(TextLanguage.EN, ENGLISH_NAME, debrief.provider.request(1))
      assertAsked(TextLanguage.RU, RUSSIAN_NAME, debrief.provider.request(2))
      assertTrue(SECOND_QUESTION in debrief.provider.request(2), "the second question is lost")
    }

  @Test
  fun `Retry after a failed request uses the language of the moment of Retry`() =
    runTest(dispatcher) {
      val debrief = opened(TextLanguage.RU, null, ALL_FACTS)
      debrief.viewModel.onEvent(Event.Continue)
      advanceUntilIdle()
      assertIs<DebriefUiState.Failed>(debrief.phase)

      debrief.catalog.switchTo(TextLanguage.EN)
      advanceUntilIdle()
      debrief.viewModel.onEvent(Event.Retry)
      advanceUntilIdle()

      assertAsked(TextLanguage.EN, ENGLISH_NAME, debrief.provider.request(1))
      assertIs<DebriefUiState.Review>(debrief.phase)
    }

  @Test
  fun `Retry uses the new language when the change came during the lost request`() =
    runTest(dispatcher) {
      val debrief = opened(TextLanguage.EN, null, ALL_FACTS)
      val gate = CompletableDeferred<Unit>()
      debrief.provider.gate = gate
      debrief.viewModel.onEvent(Event.Continue)
      advanceUntilIdle()
      assertEquals(1, debrief.provider.requests)

      debrief.catalog.switchTo(TextLanguage.RU)
      advanceUntilIdle()
      gate.complete(Unit)
      advanceUntilIdle()
      assertIs<DebriefUiState.Failed>(debrief.phase)
      debrief.viewModel.onEvent(Event.Retry)
      advanceUntilIdle()

      assertAsked(TextLanguage.RU, RUSSIAN_NAME, debrief.provider.request(1))
    }

  @Test
  fun `a change before Continue starts no request and keeps the note and the effort`() =
    runTest(dispatcher) {
      val debrief = opened(TextLanguage.RU, ALL_FACTS)

      debrief.catalog.switchTo(TextLanguage.EN)
      advanceUntilIdle()

      assertEquals(0, debrief.provider.requests)
      assertEquals(DebriefUiState.Idle, debrief.phase)
      assertEquals(LANGUAGE_NOTE, debrief.ready.summary.howItWent)
      assertEquals(7, debrief.ready.summary.effort)
    }

  @Test
  fun `a change while a question waits starts no request and keeps the question and the answer`() =
    runTest(dispatcher) {
      val debrief = opened(TextLanguage.RU, asksAboutReps(RUSSIAN_QUESTION), ALL_FACTS)
      debrief.viewModel.onEvent(Event.Continue)
      advanceUntilIdle()
      debrief.viewModel.onEvent(Event.DebriefAnswerChanged("Eig"))

      debrief.catalog.switchTo(TextLanguage.EN)
      advanceUntilIdle()

      assertEquals(1, debrief.provider.requests)
      val question = assertIs<DebriefUiState.Question>(debrief.phase)
      assertEquals(RUSSIAN_QUESTION, question.text)
      assertEquals("Eig", question.answer)
      assertEquals(LANGUAGE_NOTE, debrief.ready.summary.howItWent)
    }

  @Test
  fun `a change during the review starts no request and keeps an edited weight`() =
    runTest(dispatcher) {
      val debrief = opened(TextLanguage.RU, ALL_FACTS)
      debrief.viewModel.onEvent(Event.Continue)
      advanceUntilIdle()
      debrief.viewModel.onEvent(Event.ReviewKgChanged("s:0:0:0", 62.5))

      debrief.catalog.switchTo(TextLanguage.EN)
      advanceUntilIdle()

      assertEquals(1, debrief.provider.requests)
      val rows = assertIs<DebriefUiState.Review>(debrief.phase).rows
      assertEquals(listOf<Double?>(62.5), rows.map { it.actual?.kg })
    }

  @Test
  fun `the debrief works in the new language when its catalog text cannot be read`() =
    runTest(dispatcher) {
      val debrief = opened(TextLanguage.RU, asksAboutReps("How many reps?"), ALL_FACTS)

      debrief.catalog.unreadable = TextLanguage.EN
      debrief.catalog.switchTo(TextLanguage.EN)
      advanceUntilIdle()
      debrief.viewModel.onEvent(Event.Continue)
      advanceUntilIdle()

      val request = debrief.provider.request(0)
      assertEquals(setOf(TextLanguage.EN), request.questionLanguages)
      // Any name the user can recognize or the id, but never an empty one.
      assertTrue(
        request.exerciseName in setOf(RUSSIAN_NAME, ENGLISH_NAME, LANGUAGE_EXERCISE),
        "unexpected name: ${request.exerciseName}",
      )
      assertIs<DebriefUiState.Question>(debrief.phase)
    }

  @Test
  fun `Summary opened again after the change asks in the new language`() =
    runTest(dispatcher) {
      val left = opened(TextLanguage.RU, ALL_FACTS)
      left.catalog.switchTo(TextLanguage.EN)
      advanceUntilIdle()

      val again = LanguageDebrief(appScope, left.catalog, ALL_FACTS)
      advanceUntilIdle()
      again.describe()
      again.viewModel.onEvent(Event.Continue)
      advanceUntilIdle()

      assertAsked(TextLanguage.EN, ENGLISH_NAME, again.provider.request(0))
      assertEquals(0, left.provider.requests)
    }

  @Test
  fun `process death after the change continues in the current language`() =
    runTest(dispatcher) {
      val savedState = SavedStateHandle()
      val killed = opened(TextLanguage.RU, ALL_FACTS, savedState = savedState)
      killed.catalog.switchTo(TextLanguage.EN)
      advanceUntilIdle()

      val restored =
        LanguageDebrief(
          appScope,
          SwitchableCatalog(TextLanguage.EN),
          ALL_FACTS,
          savedState = savedState,
        )
      advanceUntilIdle()
      restored.viewModel.onEvent(Event.Continue)
      advanceUntilIdle()

      assertAsked(TextLanguage.EN, ENGLISH_NAME, restored.provider.request(0))
      assertTrue(LANGUAGE_NOTE in restored.provider.request(0), "the note is lost")
    }

  @Test
  fun `two taps on Continue right after the change send one request in the new language`() =
    runTest(dispatcher) {
      val debrief = opened(TextLanguage.RU, ALL_FACTS, ALL_FACTS)
      val reads = CompletableDeferred<Unit>()
      debrief.catalog.readGate = reads
      val network = CompletableDeferred<Unit>()
      debrief.provider.gate = network

      // The names of the new language are still being read when the taps arrive.
      debrief.catalog.switchTo(TextLanguage.EN)
      repeat(2) {
        debrief.viewModel.onEvent(Event.Continue)
        runCurrent()
      }
      reads.complete(Unit)
      advanceUntilIdle()
      network.complete(Unit)
      advanceUntilIdle()

      assertEquals(1, debrief.provider.requests)
      assertEquals(setOf(TextLanguage.EN), debrief.provider.request(0).questionLanguages)
      assertIs<DebriefUiState.Review>(debrief.phase)
    }

  /** Opens Summary in [language] and fills it up to the tap on Continue. */
  private fun TestScope.opened(
    language: TextLanguage,
    vararg answers: String?,
    savedState: SavedStateHandle = SavedStateHandle(),
  ): LanguageDebrief {
    val debrief =
      LanguageDebrief(appScope, SwitchableCatalog(language), *answers, savedState = savedState)
    advanceUntilIdle()
    debrief.describe()
    advanceUntilIdle()
    assertEquals(DebriefUiState.Idle, debrief.phase)
    return debrief
  }

  private fun assertAsked(language: TextLanguage, name: String, request: SentRequest) {
    assertEquals(setOf(language), request.questionLanguages)
    assertEquals(name, request.exerciseName)
  }
}
