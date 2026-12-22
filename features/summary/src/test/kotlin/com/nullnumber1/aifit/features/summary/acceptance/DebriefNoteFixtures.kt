package com.nullnumber1.aifit.features.summary.acceptance

import androidx.lifecycle.SavedStateHandle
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
import com.nullnumber1.aifit.core.model.history.DebriefFacts
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.features.summary.DebriefUiState
import com.nullnumber1.aifit.features.summary.SummaryReducer.Event
import com.nullnumber1.aifit.features.summary.vm.FakeDictation
import com.nullnumber1.aifit.features.summary.vm.FakeSpeechModels
import com.nullnumber1.aifit.features.summary.vm.SummaryPreviewFixtures
import com.nullnumber1.aifit.features.summary.vm.SummaryViewModel
import com.nullnumber1.aifit.features.summary.vm.SummaryVmUiState
import java.time.ZoneId
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope

internal const val OLD_NOTE = "Two sets of squats."
internal const val NEW_NOTE = "Three sets of squats at 60 kg."

internal val offline: DebriefExtraction = DebriefExtraction.Failed(AiFailureKind.Offline)

internal val noQuestion: DebriefExtraction =
  DebriefExtraction.Extracted(DebriefFacts(), null, emptyList())

internal fun question(text: String): DebriefExtraction =
  DebriefExtraction.Extracted(DebriefFacts(), text, emptyList())

/** Summary with a scripted debrief: request number n gets answer number n. */
internal class NoteDebrief(
  appScope: CoroutineScope,
  private vararg val answers: DebriefExtraction,
  savedState: SavedStateHandle = SavedStateHandle(),
) {
  private val sent = mutableListOf<DebriefExchange>()
  private val workouts = CompletedWorkouts()

  /** While set, a request stays in flight until the gate is completed. */
  var gate: CompletableDeferred<Unit>? = null

  val viewModel =
    SummaryViewModel(
      workoutId = SummaryPreviewFixtures.record.id,
      workouts = workouts,
      journal = CoachJournalUpdater { JournalOutcome.NotDue },
      clock = Clock.System,
      zone = ZoneId.of("UTC"),
      savedStateHandle = savedState,
      appScope = appScope,
      dictation = FakeDictation(),
      speechModels = FakeSpeechModels(),
      debriefRunnerFactory = Runners(),
    )

  val requests: Int
    get() = sent.size

  val feedback: List<Feedback>
    get() = workouts.feedback

  val ready: SummaryVmUiState.Ready
    get() = viewModel.state.value as SummaryVmUiState.Ready

  val phase: DebriefUiState?
    get() = ready.summary.debrief

  /** The request number [index]; a missing one fails as an assertion. */
  fun request(index: Int): DebriefExchange {
    assertTrue(index < sent.size, "expected request ${index + 1}, sent ${sent.size}")
    return sent[index]
  }

  fun describe(note: String = OLD_NOTE) {
    viewModel.onEvent(Event.EffortChanged(7))
    viewModel.onEvent(Event.HowItWentChanged(note))
    viewModel.onEvent(Event.Continue)
  }

  fun editNote(note: String) = viewModel.onEvent(Event.HowItWentChanged(note))

  fun answer(text: String) {
    viewModel.onEvent(Event.DebriefAnswerChanged(text))
    viewModel.onEvent(Event.SendAnswer)
  }

  private inner class Runners : DebriefRunnerFactory {
    override fun create(
      plan: WorkoutPlan,
      metconDrafts: List<MetconResult>,
      runElapsedSec: Int?,
      language: TextLanguage,
      exerciseNames: Map<String, String>,
    ): DebriefRunner = DebriefRunner { exchange ->
      sent += exchange
      val answer = answers.getOrNull(sent.lastIndex) ?: offline
      gate?.await()
      answer
    }
  }
}

private class CompletedWorkouts : WorkoutRepository by SummaryPreviewFixtures.workouts {
  val feedback = mutableListOf<Feedback>()

  override suspend fun saveDebriefFacts(id: String, facts: DebriefFacts) = Unit

  override suspend fun complete(id: String, feedback: Feedback, at: Instant) {
    this.feedback += feedback
  }
}
