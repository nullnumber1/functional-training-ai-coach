package com.nullnumber1.aifit.acceptance

import android.content.Context
import android.content.res.Configuration
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ai.usecase.WorkoutGenerator
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.settings.AiSettings
import com.nullnumber1.aifit.core.data.settings.SettingsRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.CheckinOptions
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.timer.runtime.TimerStatus
import com.nullnumber1.aifit.core.timer.runtime.WorkoutTimerController
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.checkin.R as CheckinR
import com.nullnumber1.aifit.features.checkin.today.RUN_PLACE_CONFIRM_TAG
import com.nullnumber1.aifit.features.checkin.vm.TodayRoute
import com.nullnumber1.aifit.features.checkin.vm.TodayViewModel
import com.nullnumber1.aifit.features.history.HistoryView
import com.nullnumber1.aifit.features.history.R as HistoryR
import com.nullnumber1.aifit.features.history.vm.HistoryDetailRoute
import com.nullnumber1.aifit.features.history.vm.HistoryDetailViewModel
import com.nullnumber1.aifit.features.history.vm.HistoryListViewModel
import com.nullnumber1.aifit.features.history.vm.HistoryRoute
import com.nullnumber1.aifit.features.history.vm.ProgressViewModel
import com.nullnumber1.aifit.features.workout.run.vm.WorkoutRunRoute
import com.nullnumber1.aifit.features.workout.run.vm.WorkoutRunViewModel
import java.lang.reflect.Proxy
import java.time.ZoneId
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val RUN_ID = "synthetic-free-run"
private const val RUN_PARK = "synthetic-park"
private const val RUN_PARK_NAME = "Synthetic park"

/** The neutral title that a free run stores, and its localized form. */
private const val STORED_RUN = "Run"
private const val RUSSIAN_RUN = "Бег"
private const val COACH_RUN = "Лёгкий кросс у реки"

private const val RUSSIAN = "ru-w411dp-h891dp-xxhdpi"
private const val ENGLISH = "en-w411dp-h891dp-xxhdpi"

private val runDay: Instant = Instant.parse("2026-12-11T10:00:00Z")

private val measuredRun = SetLog(0, 0, 0, null, null, 1_500, true, 5_000.0)

/** A run session in the form the app stores it; the coach differs only by its own title. */
private fun runRecord(
  title: String = STORED_RUN,
  status: WorkoutStatus = WorkoutStatus.Completed,
  log: SetLog? = null,
): WorkoutRecord {
  val completed = status == WorkoutStatus.Completed
  return WorkoutRecord(
    id = RUN_ID,
    createdAt = runDay,
    status = status,
    checkin = null,
    plan = runPlan(title),
    promptVersion = 0,
    edits = emptyList(),
    setLogs = listOfNotNull(log),
    metconResults = emptyList(),
    feedback = if (completed) Feedback(5, null, emptyMap()) else null,
    completedAt = if (completed) runDay else null,
    startedAt = runDay,
    placeId = RUN_PARK,
  )
}

private fun runPlan(title: String) =
  WorkoutPlan(
    title = title,
    rationale = "",
    estimatedMinutes = 60,
    blocks =
      listOf(
        Block(
          kind = BlockKind.Metcon,
          format = BlockFormat.ForTime,
          timer = TimerSpec(null, null, null, null, null, null),
          items = listOf(Item("outdoor_run", null, 1, null, null, null, null, null, null, null)),
          note = null,
        ),
      ),
  )

/** Acceptance tests of #634: the real screens over one stored run session. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = RUSSIAN)
class FreeRunTitleAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val context: Context = ApplicationProvider.getApplicationContext()
  private val zone = ZoneId.of("UTC")
  private val appScope = CoroutineScope(Dispatchers.Unconfined)

  @AfterTest
  fun tearDown() {
    appScope.cancel()
  }

  @Test
  fun `the run screen shows the localized title of a free run`() {
    showRunScreen(runRecord(status = WorkoutStatus.InProgress))

    assertTitle(RUSSIAN_RUN, absent = STORED_RUN)
  }

  @Test
  fun `the restored run screen shows the localized title after process death`() {
    val workouts = RunTitleWorkouts(runRecord(status = WorkoutStatus.InProgress))
    val savedState = SavedStateHandle()
    var viewModel = runViewModel(workouts, savedState)
    val restoration = StateRestorationTester(compose)
    restoration.setContent {
      Host { WorkoutRunRoute(viewModel, onOpenSummary = {}, onBack = {}, workoutId = RUN_ID) }
    }
    compose.waitForIdle()

    viewModel =
      runViewModel(
        workouts,
        SavedStateHandle(savedState.keys().associateWith { savedState.get<Any>(it) }),
      )
    restoration.emulateSavedInstanceStateRestore()

    assertTitle(RUSSIAN_RUN, absent = STORED_RUN)
  }

  @Test
  fun `History shows the localized title of a free run without a log`() {
    showHistory(runRecord())

    assertTitle(RUSSIAN_RUN, absent = STORED_RUN)
  }

  @Test
  fun `History shows the localized title of a free run with a log`() {
    showHistory(runRecord(log = measuredRun))

    assertTitle(RUSSIAN_RUN, absent = STORED_RUN)
  }

  @Test
  fun `a free run of a deleted place keeps the localized title in History`() {
    showHistory(runRecord(), places = emptyMap())

    assertTitle(RUSSIAN_RUN, absent = STORED_RUN)
  }

  @Test
  fun `the row in History has the localized title after the run was opened and closed`() {
    val workouts = RunTitleWorkouts(runRecord())
    val list = historyViewModel(workouts)
    val progress = progressViewModel(workouts)
    val detail = detailViewModel(workouts)
    var opened by mutableStateOf(false)
    compose.setContent {
      Host {
        if (opened) HistoryDetailRoute(detail, onBack = { opened = false })
        else
          HistoryRoute(
            viewModel = list,
            progressViewModel = progress,
            view = HistoryView.Workouts,
            onViewChange = {},
            onOpen = { opened = true },
          )
      }
    }
    compose.waitForIdle()
    compose.onNodeWithText(RUN_PARK_NAME).performClick()
    compose.waitForIdle()
    assertTrue(opened, "setup: the row opens the run")

    compose
      .onNodeWithContentDescription(context.getString(HistoryR.string.history_detail_back))
      .performClick()
    compose.waitForIdle()

    assertTrue(!opened, "setup: Back returns to the list")
    assertTitle(RUSSIAN_RUN, absent = STORED_RUN)
  }

  @Test
  @Config(qualifiers = ENGLISH)
  fun `the title in an open History follows the app language`() {
    val workouts = RunTitleWorkouts(runRecord())
    val viewModel = historyViewModel(workouts)
    val progress = progressViewModel(workouts)
    var language by mutableStateOf("en")
    compose.setContent {
      Host {
        InLanguage(language) {
          HistoryRoute(
            viewModel = viewModel,
            progressViewModel = progress,
            view = HistoryView.Workouts,
            onViewChange = {},
            onOpen = {},
          )
        }
      }
    }
    compose.waitForIdle()
    assertTitle(STORED_RUN, absent = RUSSIAN_RUN)

    compose.runOnIdle { language = "ru" }

    assertTitle(RUSSIAN_RUN, absent = STORED_RUN)
  }

  @Test
  fun `Today and History detail keep the localized title of a free run`() {
    val running = RunTitleWorkouts(runRecord(status = WorkoutStatus.InProgress))
    val finished = RunTitleWorkouts(runRecord())
    val today = todayViewModel(running)
    val detail = detailViewModel(finished)
    var onToday by mutableStateOf(true)
    compose.setContent {
      Host {
        if (onToday) {
          TodayRoute(
            viewModel = today,
            onOpenPreview = { _, _ -> },
            onOpenRun = {},
            onCheckin = {},
            onOpenSettings = {},
          )
        } else {
          HistoryDetailRoute(detail, onBack = {})
        }
      }
    }
    compose.waitForIdle()
    assertTitle(RUSSIAN_RUN, absent = STORED_RUN)

    compose.runOnIdle { onToday = false }

    assertTitle(RUSSIAN_RUN, absent = STORED_RUN)
  }

  @Test
  fun `Today keeps the title of a run from the coach`() {
    val viewModel = todayViewModel(RunTitleWorkouts(runRecord(COACH_RUN, WorkoutStatus.InProgress)))
    showToday(viewModel)

    assertTitle(COACH_RUN, absent = RUSSIAN_RUN)
  }

  @Test
  fun `the run screen keeps the title of a run from the coach`() {
    showRunScreen(runRecord(COACH_RUN, WorkoutStatus.InProgress))

    assertTitle(COACH_RUN, absent = RUSSIAN_RUN)
  }

  @Test
  fun `History keeps the title of a run from the coach without a log`() {
    showHistory(runRecord(COACH_RUN))

    assertTitle(COACH_RUN, absent = RUSSIAN_RUN)
  }

  @Test
  fun `History keeps the title of a run from the coach with a log`() {
    showHistory(runRecord(COACH_RUN, log = measuredRun))

    assertTitle(COACH_RUN, absent = RUSSIAN_RUN)
  }

  @Test
  fun `History detail keeps the title of a run from the coach`() {
    val viewModel = detailViewModel(RunTitleWorkouts(runRecord(COACH_RUN, log = measuredRun)))
    compose.setContent { Host { HistoryDetailRoute(viewModel, onBack = {}) } }

    assertTitle(COACH_RUN, absent = RUSSIAN_RUN)
  }

  @Test
  @Config(qualifiers = ENGLISH)
  fun `the run screen in English shows the same title as before`() {
    showRunScreen(runRecord(status = WorkoutStatus.InProgress))

    assertTitle(STORED_RUN, absent = RUSSIAN_RUN)
  }

  @Test
  fun `a run started in Russian is stored with the neutral title`() {
    val workouts = RunTitleWorkouts(null)
    val viewModel = todayViewModel(workouts)
    showToday(viewModel)
    compose.waitForIdle()

    compose.onNodeWithText(context.getString(CheckinR.string.today_start_run)).performClick()
    compose.waitForIdle()
    compose.onNodeWithText(RUN_PARK_NAME).performClick()
    compose.onNodeWithTag(RUN_PLACE_CONFIRM_TAG).performClick()
    compose.waitForIdle()

    assertEquals(listOf(STORED_RUN), workouts.created.map { it.title })
  }

  private fun showRunScreen(record: WorkoutRecord) {
    val viewModel = runViewModel(RunTitleWorkouts(record), SavedStateHandle())
    compose.setContent {
      Host { WorkoutRunRoute(viewModel, onOpenSummary = {}, onBack = {}, workoutId = RUN_ID) }
    }
  }

  private fun showHistory(
    record: WorkoutRecord,
    places: Map<String, String> = mapOf(RUN_PARK to RUN_PARK_NAME),
  ) {
    val workouts = RunTitleWorkouts(record, places)
    val viewModel = historyViewModel(workouts)
    val progress = progressViewModel(workouts)
    compose.setContent {
      Host {
        HistoryRoute(
          viewModel = viewModel,
          progressViewModel = progress,
          view = HistoryView.Workouts,
          onViewChange = {},
          onOpen = {},
        )
      }
    }
  }

  private fun assertTitle(title: String, absent: String) {
    compose.waitForIdle()
    assertTrue(nodesWith(title) > 0, "no title '$title'; '$absent': ${nodesWith(absent)}")
    assertEquals(0, nodesWith(absent), "views with the text '$absent'")
  }

  private fun nodesWith(text: String): Int =
    compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().size

  private fun runViewModel(workouts: WorkoutRepository, savedState: SavedStateHandle) =
    WorkoutRunViewModel(
      workoutId = RUN_ID,
      workouts = workouts,
      catalog = RunTitleCatalog,
      timer = StoppedTimer,
      savedState = savedState,
      text = { context.getString(it) },
      clock = RunTitleClock,
      appScope = appScope,
    )

  private fun historyViewModel(workouts: WorkoutRepository) =
    HistoryListViewModel(workouts, zone, RunTitleClock)

  private fun progressViewModel(workouts: WorkoutRepository) =
    ProgressViewModel(workouts, RunTitleCatalog, RunTitleClock, zone)

  private fun detailViewModel(workouts: WorkoutRepository) =
    HistoryDetailViewModel(RUN_ID, workouts, RunTitleCatalog, zone, RunTitleClock)

  private fun todayViewModel(workouts: WorkoutRepository) =
    TodayViewModel(
      workouts = workouts,
      settings = runTitleSettings(),
      generator = RunTitleGenerator,
      clock = RunTitleClock,
      zone = zone,
    )

  private fun showToday(viewModel: TodayViewModel) {
    compose.setContent {
      Host {
        TodayRoute(
          viewModel = viewModel,
          onOpenPreview = { _, _ -> },
          onOpenRun = {},
          onCheckin = {},
          onOpenSettings = {},
        )
      }
    }
  }

  @Composable
  private fun Host(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalActivityResultRegistryOwner provides RunTitleNoPermissions) {
      AppTheme { Surface { content() } }
    }
  }

  /** The configuration change that a new app language brings to an open screen. */
  @Composable
  private fun InLanguage(tag: String, content: @Composable () -> Unit) {
    val base = LocalContext.current
    val current = LocalConfiguration.current
    val configuration =
      remember(tag) {
        Configuration(current).apply { setLocale(Locale.forLanguageTag(tag)) }
      }
    val localized = remember(configuration) { base.createConfigurationContext(configuration) }
    CompositionLocalProvider(
      LocalContext provides localized,
      LocalResources provides localized.resources,
      LocalConfiguration provides configuration,
      content = content,
    )
  }
}

private object RunTitleClock : Clock {
  override fun now(): Instant = runDay
}

private object RunTitleNoPermissions : ActivityResultRegistryOwner {
  override val activityResultRegistry =
    object : ActivityResultRegistry() {
      override fun <I, O> onLaunch(
        requestCode: Int,
        contract: ActivityResultContract<I, O>,
        input: I,
        options: ActivityOptionsCompat?,
      ) = Unit
    }
}

private object RunTitleCatalog : CatalogRepository {
  private val run =
    Exercise(
      id = ExerciseId("outdoor_run"),
      name = "Outdoor Run",
      pattern = MovementPattern.Locomotion,
      equipment = listOf(Equipment.RunningRoute),
    )

  override fun observeAll(): Flow<List<Exercise>> = flowOf(listOf(run))

  override suspend fun all(): List<Exercise> = listOf(run)

  override suspend fun custom(): List<Exercise> = emptyList()

  override suspend fun addCustom(newExercise: NewExercise) = error("not used by the titles")

  override suspend fun replaceCustom(exercises: List<Exercise>) = error("not used by the titles")
}

private object RunTitleGenerator : WorkoutGenerator {
  private val park =
    Place(
      id = RUN_PARK,
      name = RUN_PARK_NAME,
      type = PlaceType.Outdoors,
      inventory = mapOf(EquipmentRef.BuiltIn(Equipment.RunningRoute) to EquipmentStatus.Available),
    )

  override suspend fun checkinOptions() = CheckinOptions(places = listOf(park))

  override suspend fun generate(checkin: Checkin?) = error("A free run is not generated")
}

/** The clock of the block has not been started. */
private object StoppedTimer : WorkoutTimerController {
  override val status: StateFlow<TimerStatus?> = MutableStateFlow(null)

  override fun startBlock(
    workoutId: String,
    blockIndex: Int,
    format: BlockFormat,
    spec: TimerSpec,
  ) = Unit

  override fun startRest(workoutId: String, blockIndex: Int, seconds: Int) = Unit

  override fun pause() = Unit

  override fun resume() = Unit

  override fun skipPhase() = Unit

  override fun finish() = Unit

  override fun stop() = Unit

  override fun clearSnapshot() = Unit
}

private inline fun <reified T : Any> unusedByTitles(): T =
  Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
    error("${method.name} is not used by the titles")
  } as T

private class RunTitleWorkouts(
  stored: WorkoutRecord?,
  private val places: Map<String, String> = mapOf(RUN_PARK to RUN_PARK_NAME),
) : WorkoutRepository by unusedByTitles<WorkoutRepository>() {
  private val records = MutableStateFlow(listOfNotNull(stored))
  val created = mutableListOf<WorkoutPlan>()

  override fun observeAll(): Flow<List<WorkoutRecord>> = records

  override fun observe(id: String): Flow<WorkoutRecord?> = records.map { list ->
    list.firstOrNull { it.id == id }
  }

  override suspend fun get(id: String): WorkoutRecord? = records.value.firstOrNull { it.id == id }

  override fun observeNext(): Flow<WorkoutRecord?> = records.map { list ->
    list.firstOrNull { it.status == WorkoutStatus.InProgress }
  }

  override suspend fun all(): List<WorkoutRecord> = records.value

  override fun observePlaceNames(): Flow<Map<String, String>> = flowOf(places)

  override fun observePlaceTypes(): Flow<Map<String, PlaceType>> = flowOf(emptyMap())

  override suspend fun createRunSession(plan: WorkoutPlan, placeId: String, at: Instant): String {
    created += plan
    return RUN_ID
  }
}

private fun runTitleSettings(): SettingsRepository =
  object : SettingsRepository by unusedByTitles<SettingsRepository>() {
    override val ai: Flow<AiSettings> =
      flowOf(AiSettings("https://example.test/v1/", "synthetic-model", 16_000, true))

    override suspend fun apiKey(): String = "synthetic-key"
  }
