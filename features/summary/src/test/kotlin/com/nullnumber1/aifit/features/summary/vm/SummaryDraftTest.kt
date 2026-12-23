package com.nullnumber1.aifit.features.summary.vm

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.ai.usecase.CoachJournalUpdater
import com.nullnumber1.aifit.core.ai.usecase.DebriefExtraction
import com.nullnumber1.aifit.core.ai.usecase.DebriefRunner
import com.nullnumber1.aifit.core.ai.usecase.DebriefRunnerFactory
import com.nullnumber1.aifit.core.ai.usecase.JournalOutcome
import com.nullnumber1.aifit.core.data.workout.DebriefDraft
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.model.history.DebriefFacts
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.features.summary.DebriefUiState
import com.nullnumber1.aifit.features.summary.SummaryReducer.Event
import java.io.IOException
import java.time.ZoneId
import kotlin.reflect.KClass
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Leaving the summary keeps its form with the workout (#689). Every opening below has a navigation
 * entry of its own, so nothing comes from the saved state unless a test passes one.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class SummaryDraftTest {
  private val dispatcher = StandardTestDispatcher()
  private val appScope = CoroutineScope(dispatcher)
  private val workouts = DraftWorkouts()
  private val requests = Requests()

  @Before fun setUp() = Dispatchers.setMain(dispatcher)

  @After
  fun tearDown() {
    appScope.cancel()
    Dispatchers.resetMain()
  }

  @Test
  fun `the form is shown again after leaving before Continue`() =
    runTest(dispatcher) {
      val screen = opened()
      fill(screen)

      // Back right after the last change: the write has not started yet.
      screen.leave()
      advanceUntilIdle()

      assertForm(opened())
    }

  @Test
  fun `the form is shown again after a failed request, a question and a review`() =
    runTest(dispatcher) {
      val answers =
        mapOf<DebriefExtraction, KClass<out DebriefUiState>>(
          DebriefExtraction.Failed(AiFailureKind.Offline) to DebriefUiState.Failed::class,
          DebriefExtraction.Extracted(DebriefFacts(), "How far?", emptyList()) to
            DebriefUiState.Question::class,
          DebriefExtraction.Extracted(DebriefFacts(), null, emptyList()) to
            DebriefUiState.Review::class,
        )

      answers.forEach { (answer, phase) ->
        workouts.drafts.clear()
        requests.answer = answer
        val screen = opened()
        fill(screen)
        screen.viewModel.onEvent(Event.Continue)
        advanceUntilIdle()
        assertEquals(phase, screen.ready.summary.debrief?.let { it::class })

        screen.leave()

        val reopened = opened()
        assertForm(reopened)
        assertEquals(DebriefUiState.Idle, reopened.ready.summary.debrief)
      }
    }

  @Test
  fun `leaving during a request cancels it and a late answer changes nothing`() =
    runTest(dispatcher) {
      val gate = CompletableDeferred<Unit>()
      requests.gate = gate
      val screen = opened()
      fill(screen)
      screen.viewModel.onEvent(Event.Continue)
      advanceUntilIdle()

      screen.leave()
      advanceUntilIdle()
      assertTrue(requests.cancelled)
      val reopened = opened()
      gate.complete(Unit)
      advanceUntilIdle()

      assertForm(reopened)
      assertEquals(DebriefUiState.Idle, reopened.ready.summary.debrief)
    }

  @Test
  fun `Continue after a return sends the stored note`() =
    runTest(dispatcher) {
      opened().also(::fill).leave()
      advanceUntilIdle()

      opened().viewModel.onEvent(Event.Continue)
      advanceUntilIdle()

      assertEquals(listOf(NOTE), requests.notes)
    }

  @Test
  fun `the form of one workout is not shown in another`() =
    runTest(dispatcher) {
      opened().also(::fill).leave()
      advanceUntilIdle()

      val other = opened(id = OTHER_ID)

      assertEquals(null, other.ready.summary.effort)
      assertEquals("", other.ready.summary.howItWent)
      assertTrue(other.ready.summary.blocks.all { it.rating == null })
    }

  @Test
  fun `marks of blocks the plan no longer has are dropped`() =
    runTest(dispatcher) {
      val ratings = mapOf(0 to BlockRating.Easy, 1 to BlockRating.Hard)
      workouts.drafts[ID] = DebriefDraft(8, NOTE, ratings)
      val plan = SummaryPreviewFixtures.record.plan
      workouts.plan = plan.copy(blocks = plan.blocks.take(1))

      val screen = opened()

      assertEquals(
        listOf<BlockRating?>(BlockRating.Easy),
        screen.ready.summary.blocks.map { it.rating },
      )
      assertEquals(8, screen.ready.summary.effort)
      assertEquals(NOTE, screen.ready.summary.howItWent)
    }

  @Test
  fun `a stored form is limited like a typed one`() =
    runTest(dispatcher) {
      workouts.drafts[ID] = DebriefDraft(effort = 11, howItWent = "x".repeat(2_001))

      val screen = opened()

      assertEquals(2_000, screen.ready.summary.howItWent.length)
      assertEquals(null, screen.ready.summary.effort)
      screen.viewModel.onEvent(Event.HowItWentChanged("y".repeat(2_001)))
      advanceUntilIdle()
      assertEquals(2_000, workouts.drafts.getValue(ID).howItWent.length)
    }

  @Test
  fun `after a process death the newer copy of the form wins`() =
    runTest(dispatcher) {
      val older = SavedStateHandle(mapOf(KEY_HOW_IT_WENT to "Older.", KEY_DRAFT_REVISION to 4L))
      workouts.drafts[ID] = DebriefDraft(8, NOTE, revision = 5)
      assertEquals(NOTE, opened(handle = older).ready.summary.howItWent)
      assertEquals(NOTE, older.get<String>(KEY_HOW_IT_WENT))

      // The process ended before the last change reached the database.
      val newer = SavedStateHandle(mapOf(KEY_HOW_IT_WENT to "Newer.", KEY_DRAFT_REVISION to 6L))
      val screen = opened(handle = newer)
      assertEquals("Newer.", screen.ready.summary.howItWent)

      // Back without another change: the newer copy is with the workout already.
      screen.leave()
      advanceUntilIdle()
      assertEquals("Newer.", opened().ready.summary.howItWent)
    }

  @Test
  fun `a form that cannot be read is an error and is not overwritten`() =
    runTest(dispatcher) {
      workouts.drafts[ID] = DebriefDraft(8, NOTE)
      workouts.readFailure = IOException("synthetic read failure")
      val screen = opened()
      assertEquals(SummaryVmUiState.Error, screen.viewModel.state.value)

      workouts.readFailure = null
      screen.viewModel.retryLoad()
      advanceUntilIdle()

      assertEquals(NOTE, screen.ready.summary.howItWent)
    }

  @Test
  fun `a failed write keeps the screen and the next change stores the whole form`() =
    runTest(dispatcher) {
      val screen = opened()
      workouts.writeFailure = IOException("synthetic write failure")
      screen.viewModel.onEvent(Event.EffortChanged(8))
      advanceUntilIdle()
      assertEquals(8, screen.ready.summary.effort)

      workouts.writeFailure = null
      screen.viewModel.onEvent(Event.HowItWentChanged(NOTE))
      advanceUntilIdle()

      assertEquals(DebriefDraft(8, NOTE, revision = 2), workouts.drafts[ID])
    }

  @Test
  fun `quick typing writes only the newest form`() =
    runTest(dispatcher) {
      val screen = opened()

      NOTE.indices.forEach { end ->
        screen.viewModel.onEvent(Event.HowItWentChanged(NOTE.take(end + 1)))
      }
      advanceUntilIdle()

      assertEquals(listOf(NOTE), workouts.writes.map { it.howItWent })
    }

  private fun fill(screen: Screen) {
    screen.viewModel.onEvent(Event.EffortChanged(8))
    screen.viewModel.onEvent(Event.BlockRatingChanged(1, BlockRating.Hard))
    screen.viewModel.onEvent(Event.HowItWentChanged(NOTE))
  }

  private fun assertForm(screen: Screen) {
    assertEquals(8, screen.ready.summary.effort)
    assertEquals(listOf(null, BlockRating.Hard), screen.ready.summary.blocks.map { it.rating })
    assertEquals(NOTE, screen.ready.summary.howItWent)
  }

  private fun TestScope.opened(
    id: String = ID,
    handle: SavedStateHandle = SavedStateHandle(),
  ): Screen {
    val viewModel =
      SummaryViewModel(
        workoutId = id,
        workouts = workouts,
        journal = CoachJournalUpdater { JournalOutcome.NotDue },
        clock = Clock.System,
        zone = ZoneId.of("UTC"),
        savedStateHandle = handle,
        appScope = appScope,
        dictation = FakeDictation(),
        speechModels = FakeSpeechModels(),
        debriefRunnerFactory = requests,
      )
    advanceUntilIdle()
    return Screen(viewModel)
  }

  /** One opening of the summary; [leave] clears its ViewModel as Back does. */
  private class Screen(val viewModel: SummaryViewModel) {
    private val store = ViewModelStore().apply { put("summary", viewModel) }

    val ready: SummaryVmUiState.Ready
      get() = assertIs<SummaryVmUiState.Ready>(viewModel.state.value)

    fun leave() = store.clear()
  }

  private class Requests : DebriefRunnerFactory {
    var answer: DebriefExtraction = DebriefExtraction.Failed(AiFailureKind.Offline)
    var gate: CompletableDeferred<Unit>? = null
    var cancelled = false
    val notes = mutableListOf<String>()

    override fun create(
      plan: WorkoutPlan,
      metconDrafts: List<MetconResult>,
      runElapsedSec: Int?,
      language: TextLanguage,
      exerciseNames: Map<String, String>,
    ): DebriefRunner = DebriefRunner { exchange ->
      notes += exchange.text
      var answered = false
      try {
        gate?.await()
        answered = true
      } finally {
        cancelled = !answered
      }
      answer
    }
  }

  private class DraftWorkouts : WorkoutRepository by SummaryPreviewFixtures.workouts {
    val drafts = mutableMapOf<String, DebriefDraft>()
    val writes = mutableListOf<DebriefDraft>()
    var plan: WorkoutPlan = SummaryPreviewFixtures.record.plan
    var readFailure: Exception? = null
    var writeFailure: Exception? = null

    override suspend fun get(id: String): WorkoutRecord =
      SummaryPreviewFixtures.record.copy(id = id, plan = plan)

    override suspend fun debriefDraft(id: String): DebriefDraft? {
      readFailure?.let { throw it }
      return drafts[id]
    }

    override suspend fun saveDebriefDraft(id: String, draft: DebriefDraft) {
      writeFailure?.let { throw it }
      writes += draft
      drafts[id] = draft
    }
  }

  private companion object {
    val ID = SummaryPreviewFixtures.record.id
    const val OTHER_ID = "other-workout"
    const val NOTE = "Two sets of squats."
  }
}
