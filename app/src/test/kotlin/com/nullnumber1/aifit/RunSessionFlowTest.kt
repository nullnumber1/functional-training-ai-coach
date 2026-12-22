package com.nullnumber1.aifit

import android.content.Context
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ai.usecase.ReworkOutcome
import com.nullnumber1.aifit.core.ai.usecase.WorkoutGenerator
import com.nullnumber1.aifit.core.ai.usecase.WorkoutReworker
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.settings.AiSettings
import com.nullnumber1.aifit.core.data.settings.AppearanceSettings
import com.nullnumber1.aifit.core.data.settings.SettingsRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.CheckinOptions
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.model.history.isRunSession
import com.nullnumber1.aifit.core.timer.FinishReason
import com.nullnumber1.aifit.core.timer.TimerEngine
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.core.timer.TimerState
import com.nullnumber1.aifit.core.timer.runtime.TimerStatus
import com.nullnumber1.aifit.core.timer.runtime.WorkoutTimerController
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.checkin.R as CheckinR
import com.nullnumber1.aifit.features.checkin.today.RUN_PLACE_CONFIRM_TAG
import com.nullnumber1.aifit.features.checkin.vm.TodayRoute
import com.nullnumber1.aifit.features.checkin.vm.TodayViewModel
import com.nullnumber1.aifit.features.history.HistoryView
import com.nullnumber1.aifit.features.history.vm.HistoryListViewModel
import com.nullnumber1.aifit.features.history.vm.HistoryRoute
import com.nullnumber1.aifit.features.history.vm.ProgressViewModel
import com.nullnumber1.aifit.features.workout.R as WorkoutR
import com.nullnumber1.aifit.features.workout.run.vm.WorkoutRunRoute
import com.nullnumber1.aifit.features.workout.run.vm.WorkoutRunViewModel
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Start a real run on Today, finish it without an in-workout log and read it back from history (F8,
 * F18, F13). The measured time is kept as a timer draft for the debrief.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunSessionFlowTest {

  @get:Rule val compose = createComposeRule()

  private val context: Context = ApplicationProvider.getApplicationContext()
  private val zone = ZoneId.of("UTC")
  private val now = Instant.parse("2026-12-11T10:00:00Z")
  private val appScope = CoroutineScope(Dispatchers.Unconfined)
  private lateinit var workouts: InMemoryWorkouts

  @AfterTest
  fun tearDown() {
    appScope.cancel()
  }

  @Test
  fun `a run from today is finished without a log and appears in history`() {
    workouts = InMemoryWorkouts(now)
    val completion = CompletableDeferred<Unit>()

    compose.setContent {
      CompositionLocalProvider(LocalActivityResultRegistryOwner provides NoPermissionsOwner()) {
        AppTheme {
          Surface {
            Flow(completion)
          }
        }
      }
    }

    compose.onNodeWithText(label(CheckinR.string.today_start_run)).performClick()
    compose.waitForIdle()
    compose.onNodeWithText("Park").performClick()
    compose.onNodeWithTag(RUN_PLACE_CONFIRM_TAG).performClick()
    compose.waitUntil(timeoutMillis = 5_000) {
      compose
        .onAllNodesWithContentDescription(label(WorkoutR.string.run_start))
        .fetchSemanticsNodes()
        .isNotEmpty()
    }

    compose.onNodeWithContentDescription(label(WorkoutR.string.run_start)).performClick()
    compose.waitForIdle()
    // Ending the clock saves its measured time; no result or run log editor opens on the run.
    compose.onNodeWithText(label(WorkoutR.string.run_finish_workout)).performClick()
    compose.waitForIdle()
    compose.onNodeWithText(label(WorkoutR.string.log_time_clock)).assertDoesNotExist()

    // A quick second tap would be ignored: the measured time has to be seen first.
    compose.mainClock.advanceTimeBy(TAP_WINDOW_MS)
    compose.onNodeWithText(label(WorkoutR.string.run_finish_workout)).performClick()
    runBlocking { completion.await() }
    compose.waitForIdle()

    val saved = runBlocking { workouts.all().single() }
    assertTrue(saved.isRunSession())
    assertTrue(saved.placeId == PARK)
    assertTrue(saved.setLogs.isEmpty())
    val draft = saved.metconResults.single()
    assertEqualsInt(0, draft.blockIndex)
    assertEqualsInt(1_660, draft.timeSec)
    compose.onNodeWithText("Run").assertIsDisplayed()
    compose.onNodeWithText("Park").assertIsDisplayed()
  }

  /** All four steps use the connected hosts; only navigation between them is stubbed. */
  @Composable
  private fun Flow(completion: CompletableDeferred<Unit>) {
    val today = remember {
      TodayViewModel(
        workouts = workouts,
        settings = FlowSettings(),
        generator = RunGenerator,
        clock = FixedClock(now),
        zone = zone,
      )
    }
    val history = remember { HistoryListViewModel(workouts, zone, FixedClock(now)) }
    val progress = remember { ProgressViewModel(workouts, RunCatalog, FixedClock(now), zone) }
    var step by remember { mutableStateOf(Step.Today) }
    var runId by remember { mutableStateOf("") }
    when (step) {
      Step.Today ->
        TodayRoute(
          viewModel = today,
          onOpenPreview = { _, _ -> },
          onOpenRun = { id ->
            runId = id
            step = Step.Run
          },
          onCheckin = {},
          onOpenSettings = {},
        )
      Step.Run -> {
        val viewModel =
          remember(runId) {
            WorkoutRunViewModel(
              workoutId = runId,
              workouts = workouts,
              catalog = RunCatalog,
              timer = RunTimer,
              savedState = androidx.lifecycle.SavedStateHandle(),
              text = { context.getString(it) },
              reworker = WorkoutReworker { _, _ -> ReworkOutcome.NotConfigured },
              clock = FixedClock(now),
              appScope = appScope,
            )
          }
        WorkoutRunRoute(
          viewModel = viewModel,
          onOpenSummary = { id ->
            appScope.launch {
              workouts.complete(id, Feedback(5, "Synthetic run.", emptyMap()), now)
              completion.complete(Unit)
            }
            step = Step.History
          },
          onBack = {},
          workoutId = runId,
        )
      }
      Step.History ->
        HistoryRoute(
          viewModel = history,
          progressViewModel = progress,
          view = HistoryView.Workouts,
          onViewChange = {},
          onOpen = {},
        )
    }
  }

  private enum class Step {
    Today,
    Run,
    History,
  }

  private fun label(id: Int): String = context.getString(id)

  private fun assertEqualsInt(expected: Int, actual: Int?) = assertTrue(actual == expected)

  private class FlowSettings : SettingsRepository {
    override val appearance: Flow<AppearanceSettings>
      get() = error("not used")

    override suspend fun setAppearance(value: AppearanceSettings) = error("not used")

    override val ai: Flow<AiSettings>
      get() = flowOf(AiSettings("https://synthetic.invalid/v1", "synthetic-model", 16_000, true))

    override suspend fun setAiEndpoint(baseUrl: String, model: String) = error("not used")

    override suspend fun setTokenBudget(tokens: Int) = error("not used")

    override suspend fun apiKey(): String? = "synthetic-key"

    override suspend fun setApiKey(key: String) = error("not used")

    override suspend fun clearApiKey() = error("not used")

    override val onboardingCompleted: Flow<Boolean>
      get() = error("not used")

    override suspend fun setOnboardingCompleted() = error("not used")
  }

  private object RunGenerator : WorkoutGenerator {
    val place =
      Place(
        id = PARK,
        name = "Park",
        type = PlaceType.Outdoors,
        inventory =
          mapOf(
            EquipmentRef.BuiltIn(Equipment.RunningRoute) to EquipmentStatus.Available,
          ),
      )

    override suspend fun checkinOptions() = CheckinOptions(places = listOf(place))

    override suspend fun generate(checkin: com.nullnumber1.aifit.core.model.history.Checkin?) =
      error("A run session must not generate")
  }

  private object RunCatalog : CatalogRepository {
    private val exercise =
      Exercise(
        id = ExerciseId("outdoor_run"),
        name = "Outdoor Run",
        pattern = MovementPattern.Locomotion,
        equipment = listOf(Equipment.RunningRoute),
      )

    override fun observeAll(): Flow<List<Exercise>> = flowOf(listOf(exercise))

    override suspend fun all(): List<Exercise> = listOf(exercise)

    override suspend fun custom(): List<Exercise> = emptyList()

    override suspend fun addCustom(newExercise: com.nullnumber1.aifit.core.model.NewExercise) =
      error("not used")

    override suspend fun replaceCustom(exercises: List<Exercise>) = error("not used")
  }

  private object RunTimer : WorkoutTimerController {
    private val mutableStatus = MutableStateFlow<TimerStatus?>(null)
    override val status: StateFlow<TimerStatus?> = mutableStatus

    override fun startBlock(
      workoutId: String,
      blockIndex: Int,
      format: com.nullnumber1.aifit.core.model.BlockFormat,
      spec: com.nullnumber1.aifit.core.model.TimerSpec,
    ) {
      mutableStatus.value =
        TimerStatus(
          workoutId = workoutId,
          blockIndex = blockIndex,
          restOnly = false,
          state =
            TimerState(
              phase = TimerPhase.Work,
              phaseElapsed = 1_660.seconds,
              phaseRemaining = Duration.INFINITE,
              totalElapsed = TimerEngine.COUNTDOWN + 1_660.seconds,
              round = 1,
              totalRounds = 1,
              threeSecondWarning = false,
              finishReason = null,
            ),
          paused = false,
        )
    }

    override fun startRest(workoutId: String, blockIndex: Int, seconds: Int) = Unit

    override fun pause() = Unit

    override fun resume() = Unit

    override fun skipPhase() = Unit

    override fun finish() {
      mutableStatus.update { current ->
        current?.copy(
          state =
            current.state.copy(
              phase = TimerPhase.Finished,
              phaseRemaining = Duration.ZERO,
              finishReason = FinishReason.Manual,
            ),
        )
      }
    }

    override fun stop() {
      mutableStatus.value = null
    }

    override fun clearSnapshot() = Unit
  }

  private class NoPermissionsOwner : ActivityResultRegistryOwner {
    override val activityResultRegistry =
      object : ActivityResultRegistry() {
        override fun <I, O> onLaunch(
          requestCode: Int,
          contract: androidx.activity.result.contract.ActivityResultContract<I, O>,
          input: I,
          options: ActivityOptionsCompat?,
        ) = Unit
      }
  }

  private class FixedClock(private val instant: Instant) : Clock {
    override fun now(): Instant = instant
  }

  /** Stateful repository: the flow writes facts through it and history reads the same records. */
  private class InMemoryWorkouts(private val at: Instant) : WorkoutRepository {
    private val records = MutableStateFlow<List<WorkoutRecord>>(emptyList())

    override fun observeAll(): Flow<List<WorkoutRecord>> = records

    override fun observe(id: String): Flow<WorkoutRecord?> = records.map { list ->
      list.firstOrNull { it.id == id }
    }

    override suspend fun get(id: String): WorkoutRecord? = records.value.firstOrNull { it.id == id }

    override fun observeNext(): Flow<WorkoutRecord?> = records.map { list ->
      list.firstOrNull { it.status == WorkoutStatus.InProgress }
        ?: list.firstOrNull { it.status == WorkoutStatus.Generated }
    }

    override suspend fun recent(limit: Int): List<WorkoutRecord> = records.value.take(limit)

    override suspend fun completedCount(): Int =
      records.value.count { it.status == WorkoutStatus.Completed }

    override suspend fun all(): List<WorkoutRecord> = records.value

    override fun observePlaceNames(): Flow<Map<String, String>> = flowOf(mapOf(PARK to "Park"))

    override suspend fun createRunSession(
      plan: WorkoutPlan,
      placeId: String,
      at: Instant,
    ): String {
      val id = "run-session"
      val record =
        WorkoutRecord(
          id = id,
          createdAt = at,
          status = WorkoutStatus.InProgress,
          checkin = null,
          plan = plan,
          promptVersion = 0,
          edits = emptyList(),
          setLogs = emptyList(),
          metconResults = emptyList(),
          feedback = null,
          completedAt = null,
          completedBlocks = emptySet(),
          startedAt = at,
          placeId = placeId,
        )
      records.update { it + record }
      return id
    }

    override suspend fun start(id: String) =
      change(id) { it.copy(status = WorkoutStatus.InProgress) }

    override suspend fun logSet(id: String, log: SetLog) =
      change(id) { current ->
        current.copy(
          setLogs =
            current.setLogs.filterNot {
              it.blockIndex == log.blockIndex &&
                it.itemIndex == log.itemIndex &&
                it.setIndex == log.setIndex
            } + log,
        )
      }

    override suspend fun markBlockCompleted(id: String, blockIndex: Int) =
      change(id) { current ->
        current.copy(completedBlocks = current.completedBlocks + blockIndex)
      }

    override suspend fun complete(id: String, feedback: Feedback, at: Instant) =
      change(id) { current ->
        current.copy(
          status = WorkoutStatus.Completed,
          feedback = feedback,
          completedAt = at,
        )
      }

    override suspend fun createGenerated(
      plan: WorkoutPlan,
      checkin: com.nullnumber1.aifit.core.model.history.Checkin?,
      promptVersion: Int,
      at: Instant,
      placeId: String?,
    ): String = error("A run session does not generate")

    override suspend fun applyEdit(id: String, edit: Edit) = error("not used")

    override suspend fun saveMetconResult(id: String, result: MetconResult) = error("not used")

    override suspend fun saveTimerDraft(id: String, result: MetconResult) =
      change(id) { current -> current.copy(metconResults = current.metconResults + result) }

    override suspend fun cancel(id: String) = error("not used")

    override suspend fun restart(id: String) = error("not used")

    override suspend fun delete(id: String) = error("not used")

    override suspend fun replaceAll(records: List<WorkoutRecord>) = error("not used")

    override suspend fun insertIfAbsent(record: WorkoutRecord): Boolean = error("not used")

    private fun change(id: String, transform: (WorkoutRecord) -> WorkoutRecord) {
      records.update { list -> list.map { if (it.id == id) transform(it) else it } }
    }
  }

  private companion object {
    const val PARK = "park"
    const val TAP_WINDOW_MS = 600L
  }
}
