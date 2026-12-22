package com.nullnumber1.aifit.features.summary.vm

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ai.debrief.DebriefExchange
import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.ai.usecase.CoachJournalUpdater
import com.nullnumber1.aifit.core.ai.usecase.DebriefExtraction
import com.nullnumber1.aifit.core.ai.usecase.DebriefRunner
import com.nullnumber1.aifit.core.ai.usecase.DebriefRunnerFactory
import com.nullnumber1.aifit.core.ai.usecase.JournalOutcome
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.features.summary.SummaryReducer.Event
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Instant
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

/** The note of a debrief request around a request that is still running (#626). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class SummaryDebriefNoteTest {
  private val dispatcher = StandardTestDispatcher()
  private val appScope = CoroutineScope(dispatcher)
  private val factory = OfflineFactory()
  private val workouts = PendingWorkouts()

  @Before fun setUp() = Dispatchers.setMain(dispatcher)

  @After
  fun tearDown() {
    appScope.cancel()
    Dispatchers.resetMain()
  }

  @Test
  fun `two Retry taps before the first request starts send one request`() =
    runTest(dispatcher) {
      val viewModel = opened()
      viewModel.onEvent(Event.Continue)
      advanceUntilIdle()

      val gate = CompletableDeferred<Unit>()
      factory.gate = gate
      viewModel.onEvent(Event.Retry)
      viewModel.onEvent(Event.Retry)
      advanceUntilIdle()
      gate.complete(Unit)
      advanceUntilIdle()

      assertEquals(listOf(NOTE, NOTE), factory.notes)
    }

  @Test
  fun `a note edited while a request is running goes with the next one`() =
    runTest(dispatcher) {
      val viewModel = opened()
      val gate = CompletableDeferred<Unit>()
      factory.gate = gate
      viewModel.onEvent(Event.Continue)
      advanceUntilIdle()

      viewModel.onEvent(Event.HowItWentChanged(EDITED_NOTE))
      gate.complete(Unit)
      advanceUntilIdle()
      viewModel.onEvent(Event.Retry)
      advanceUntilIdle()
      viewModel.onEvent(Event.SaveWithoutDetails)
      advanceUntilIdle()

      assertEquals(listOf(NOTE, EDITED_NOTE), factory.notes)
      assertEquals(listOf<String?>(EDITED_NOTE), workouts.pending.map { it.howItWent })
    }

  private fun TestScope.opened(): SummaryViewModel {
    val viewModel =
      SummaryViewModel(
        workoutId = SummaryPreviewFixtures.record.id,
        workouts = workouts,
        journal = CoachJournalUpdater { JournalOutcome.NotDue },
        clock = Clock.System,
        zone = ZoneId.of("UTC"),
        savedStateHandle = SavedStateHandle(),
        appScope = appScope,
        dictation = FakeDictation(),
        speechModels = FakeSpeechModels(),
        debriefRunnerFactory = factory,
      )
    advanceUntilIdle()
    viewModel.onEvent(Event.EffortChanged(7))
    viewModel.onEvent(Event.HowItWentChanged(NOTE))
    return viewModel
  }

  /** Records the note of every request and fails it as offline once [gate] is open. */
  private class OfflineFactory : DebriefRunnerFactory {
    val notes = mutableListOf<String>()
    var gate: CompletableDeferred<Unit>? = null

    override fun create(
      plan: WorkoutPlan,
      metconDrafts: List<MetconResult>,
      runElapsedSec: Int?,
      language: TextLanguage,
      exerciseNames: Map<String, String>,
    ): DebriefRunner = DebriefRunner { exchange: DebriefExchange ->
      notes += exchange.text
      gate?.await()
      DebriefExtraction.Failed(AiFailureKind.Offline)
    }
  }

  private class PendingWorkouts : WorkoutRepository by SummaryPreviewFixtures.workouts {
    val pending = mutableListOf<Feedback>()

    override suspend fun completePendingDebrief(id: String, feedback: Feedback, at: Instant) {
      pending += feedback
    }
  }

  private companion object {
    const val NOTE = "Two sets of squats."
    const val EDITED_NOTE = "Three sets of squats."
  }
}
