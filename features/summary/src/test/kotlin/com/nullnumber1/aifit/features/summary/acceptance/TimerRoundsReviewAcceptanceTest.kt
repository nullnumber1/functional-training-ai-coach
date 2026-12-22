package com.nullnumber1.aifit.features.summary.acceptance

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ai.client.AiResult
import com.nullnumber1.aifit.core.ai.client.ChatClient
import com.nullnumber1.aifit.core.ai.client.ChatCompletion
import com.nullnumber1.aifit.core.ai.client.ChatMessage
import com.nullnumber1.aifit.core.ai.client.ChatRole
import com.nullnumber1.aifit.core.ai.usecase.ChatClientProvider
import com.nullnumber1.aifit.core.ai.usecase.CoachJournalUpdater
import com.nullnumber1.aifit.core.ai.usecase.ExtractDebriefFactory
import com.nullnumber1.aifit.core.ai.usecase.JournalOutcome
import com.nullnumber1.aifit.core.data.settings.AiSettings
import com.nullnumber1.aifit.core.data.settings.SettingsRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.EditSource
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.features.summary.DebriefUiState
import com.nullnumber1.aifit.features.summary.SummaryReducer.Event
import com.nullnumber1.aifit.features.summary.vm.FakeDictation
import com.nullnumber1.aifit.features.summary.vm.FakeSpeechModels
import com.nullnumber1.aifit.features.summary.vm.SummaryPreviewFixtures
import com.nullnumber1.aifit.features.summary.vm.SummaryViewModel
import com.nullnumber1.aifit.features.summary.vm.SummaryVmUiState
import java.lang.reflect.Proxy
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.JsonObject
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val REPEAT_METERS = 400

private fun roundsRun(sets: Int?, rounds: Int?): WorkoutPlan =
  plannedDose(
    sets = sets,
    rounds = rounds,
    format = BlockFormat.Intervals,
    distanceM = REPEAT_METERS,
  )

/**
 * Acceptance tests of #672 on Summary: the repeats in the request are the repeats behind the
 * planned total that the review shows for the same workout.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class TimerRoundsReviewAcceptanceTest {
  private val dispatcher = StandardTestDispatcher()
  private val appScope = CoroutineScope(dispatcher)

  @Before fun setUp() = Dispatchers.setMain(dispatcher)

  @After
  fun tearDown() {
    appScope.cancel()
    Dispatchers.resetMain()
  }

  @Test
  fun `the review of a run without sets plans one repeat for each round`() =
    runTest(dispatcher) {
      val debrief = reviewed(roundsRun(sets = null, rounds = 6))

      assertEquals(6, debrief.plannedRepeats())
    }

  @Test
  fun `the request has the repeats of the review for a run with sets`() =
    runTest(dispatcher) { assertSameRepeats(roundsRun(sets = 4, rounds = null), repeats = 4) }

  @Test
  fun `the request has the repeats of the review for a run with rounds only`() =
    runTest(dispatcher) { assertSameRepeats(roundsRun(sets = null, rounds = 6), repeats = 6) }

  @Test
  fun `the request has the repeats of the review for a run with sets and rounds`() =
    runTest(dispatcher) { assertSameRepeats(roundsRun(sets = 3, rounds = 5), repeats = 3) }

  @Test
  fun `the request has the repeats of the review for a run without sets and rounds`() =
    runTest(dispatcher) { assertSameRepeats(roundsRun(sets = null, rounds = null), repeats = 1) }

  @Test
  fun `a plan edited from six to four rounds is sent with four`() =
    runTest(dispatcher) {
      val before = roundsRun(sets = null, rounds = 6)
      val after = roundsRun(sets = null, rounds = 4)
      val edit =
        Edit(
          Instant.fromEpochMilliseconds(1_796_000_060_000L),
          EditSource.Manual,
          null,
          before,
          after,
        )

      val debrief = reviewed(after, edits = listOf(edit))

      assertEquals(4, debrief.sentRepeats(), debrief.sentPlan())
      assertEquals(4, debrief.plannedRepeats())
    }

  @Test
  fun `process death before Continue does not lose the rounds`() =
    runTest(dispatcher) {
      val plan = roundsRun(sets = null, rounds = 6)
      val savedState = SavedStateHandle()
      val killed = RoundsDebrief(appScope, plan, savedState = savedState)
      advanceUntilIdle()
      killed.describe()
      advanceUntilIdle()

      val restored = RoundsDebrief(appScope, plan, savedState = savedState)
      advanceUntilIdle()
      restored.viewModel.onEvent(Event.Continue)
      advanceUntilIdle()

      assertEquals(6, restored.sentRepeats(), restored.sentPlan())
    }

  private fun TestScope.assertSameRepeats(plan: WorkoutPlan, repeats: Int) {
    val debrief = reviewed(plan)
    assertEquals(repeats, debrief.plannedRepeats(), "repeats behind the plan of the review")
    assertEquals(repeats, debrief.sentRepeats(), debrief.sentPlan())
  }

  private fun TestScope.reviewed(
    plan: WorkoutPlan,
    edits: List<Edit> = emptyList(),
  ): RoundsDebrief {
    val debrief = RoundsDebrief(appScope, plan, edits)
    advanceUntilIdle()
    debrief.describe()
    debrief.viewModel.onEvent(Event.Continue)
    advanceUntilIdle()
    return debrief
  }
}

/** The real path from Continue to the request and the review; the provider is synthetic. */
private class RoundsDebrief(
  appScope: CoroutineScope,
  plan: WorkoutPlan,
  edits: List<Edit> = emptyList(),
  savedState: SavedStateHandle = SavedStateHandle(),
) {
  private val record = SummaryPreviewFixtures.record.copy(plan = plan, edits = edits)
  private val provider = RoundsProvider()

  val viewModel =
    SummaryViewModel(
      workoutId = record.id,
      workouts = RoundsWorkouts(record),
      journal = CoachJournalUpdater { JournalOutcome.NotDue },
      clock = Clock.System,
      zone = ZoneId.of("UTC"),
      savedStateHandle = savedState,
      appScope = appScope,
      dictation = FakeDictation(),
      speechModels = FakeSpeechModels(),
      debriefRunnerFactory =
        ExtractDebriefFactory(roundsSettings(), ChatClientProvider { provider }),
    )

  fun describe() {
    viewModel.onEvent(Event.EffortChanged(7))
    viewModel.onEvent(Event.HowItWentChanged("All as planned."))
  }

  /** The plan in the only request of this debrief. */
  fun sentPlan(): String {
    assertEquals(1, provider.requests.size, "sent requests")
    return provider.requests[0]
      .last { it.role == ChatRole.USER }
      .content
      .substringAfter("## Plan")
      .substringBefore("\n## ")
  }

  /** The number next to "repeats" in the run item: "repeats=6", "repeats: 6" or "6 repeats". */
  fun sentRepeats(): Int? {
    val item = sentPlan().substringAfter("Item 0:")
    val after = Regex("""(?i)\brepeats?\s*[=:]?\s*(\d+)\b""").find(item)
    val before = Regex("""(?i)\b(\d+) repeats?\b""").find(item)
    return (after ?: before)?.groupValues?.get(1)?.toInt()
  }

  /** Repeats behind the planned total of the review. */
  fun plannedRepeats(): Int {
    val ready = assertIs<SummaryVmUiState.Ready>(viewModel.state.value)
    val rows = assertIs<DebriefUiState.Review>(ready.summary.debrief).rows.of(OUTDOOR_RUN)
    assertEquals(1, rows.size, "rows of the run")
    return ((rows[0].plan.distanceM ?: 0.0) / REPEAT_METERS).toInt()
  }
}

private class RoundsProvider : ChatClient {
  val requests = mutableListOf<List<ChatMessage>>()

  override suspend fun complete(
    messages: List<ChatMessage>,
    schema: JsonObject,
    schemaName: String,
    maxTokens: Int,
  ): AiResult<ChatCompletion> {
    requests += messages
    return AiResult.Success(ChatCompletion(NOTHING_EXTRACTED, null, "stop"))
  }

  override fun close() = Unit
}

private class RoundsWorkouts(private val record: WorkoutRecord) :
  WorkoutRepository by SummaryPreviewFixtures.workouts {
  override suspend fun get(id: String): WorkoutRecord? = record.takeIf { it.id == id }
}

private fun roundsSettings(): SettingsRepository {
  val unused =
    Proxy.newProxyInstance(
      SettingsRepository::class.java.classLoader,
      arrayOf(SettingsRepository::class.java),
    ) { _, method, _ ->
      error("${method.name} is not used by the debrief")
    } as SettingsRepository
  return object : SettingsRepository by unused {
    override val ai: Flow<AiSettings> =
      flowOf(AiSettings("https://example.test/v1/", "synthetic-model", 20_000, true))

    override suspend fun apiKey(): String = "synthetic-key"
  }
}
