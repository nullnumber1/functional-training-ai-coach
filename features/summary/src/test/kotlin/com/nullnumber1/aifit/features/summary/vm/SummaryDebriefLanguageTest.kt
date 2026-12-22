package com.nullnumber1.aifit.features.summary.vm

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ai.usecase.DebriefExtraction
import com.nullnumber1.aifit.core.ai.usecase.DebriefRunner
import com.nullnumber1.aifit.core.ai.usecase.DebriefRunnerFactory
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.ExerciseText
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.DebriefFacts
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.ui.technique.TechniqueContent
import com.nullnumber1.aifit.features.summary.DebriefUiState
import com.nullnumber1.aifit.features.summary.SummaryReducer.Event
import java.io.IOException
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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

/** A technique opened from the review follows the app language, without losing review edits. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class SummaryDebriefLanguageTest {
  private val dispatcher = StandardTestDispatcher()
  private val appScope = CoroutineScope(StandardTestDispatcher())

  @Before fun setUp() = Dispatchers.setMain(dispatcher)

  @After
  fun tearDown() {
    appScope.cancel()
    Dispatchers.resetMain()
  }

  private val record =
    SummaryPreviewFixtures.record.copy(
      plan =
        WorkoutPlan(
          "Voice session",
          "Synthetic rationale.",
          40,
          listOf(
            Block(
              BlockKind.Strength,
              BlockFormat.Sets,
              TimerSpec(null, null, null, null, null, null),
              listOf(
                Item(
                  "synthetic_rpe",
                  null,
                  1,
                  8,
                  null,
                  null,
                  null,
                  Load(null, 8.0, null),
                  null,
                  null,
                ),
              ),
              null,
            ),
          ),
        ),
    )

  private class LanguageWorkouts(
    private val record: WorkoutRecord,
    private val gate: CompletableDeferred<Unit>? = null,
  ) : WorkoutRepository by SummaryPreviewFixtures.workouts {
    override suspend fun get(id: String): WorkoutRecord? {
      gate?.await()
      return record.takeIf { it.id == id }
    }
  }

  private class LanguageFactory(private val facts: DebriefFacts) : DebriefRunnerFactory {
    val languages = mutableListOf<TextLanguage>()

    override fun create(
      plan: WorkoutPlan,
      metconDrafts: List<MetconResult>,
      runElapsedSec: Int?,
      language: TextLanguage,
      exerciseNames: Map<String, String>,
    ): DebriefRunner {
      languages += language
      return DebriefRunner { DebriefExtraction.Extracted(facts, null, emptyList()) }
    }
  }

  private fun viewModel(
    catalog: CatalogRepository,
    factory: DebriefRunnerFactory,
    workout: WorkoutRecord = record,
    workoutGate: CompletableDeferred<Unit>? = null,
  ): SummaryViewModel =
    SummaryViewModel(
      workout.id,
      LanguageWorkouts(workout, workoutGate),
      SummaryPreviewFixtures.journal,
      Clock.System,
      ZoneId.of("UTC"),
      SavedStateHandle(),
      appScope,
      FakeDictation(),
      FakeSpeechModels(),
      factory,
      catalog,
    )

  private fun ready(viewModel: SummaryViewModel): SummaryVmUiState.Ready =
    viewModel.state.value as SummaryVmUiState.Ready

  private fun start(viewModel: SummaryViewModel) {
    viewModel.onEvent(Event.EffortChanged(7))
    viewModel.onEvent(Event.HowItWentChanged("One set done at 60 kg."))
    viewModel.onEvent(Event.Continue)
  }

  private fun facts(kg: Double? = 60.0) =
    DebriefFacts(setLogs = listOf(SetLog(0, 0, 0, kg, 8, null, true)))

  @Test
  fun `a technique in review follows the app language while entered kg stays`() =
    runTest(dispatcher) {
      val catalog = LanguageCatalog(TextLanguage.EN)
      val factory = LanguageFactory(facts())
      val viewModel = viewModel(catalog, factory)
      advanceUntilIdle()
      start(viewModel)
      advanceUntilIdle()

      fun row() = (ready(viewModel).summary.debrief as DebriefUiState.Review).rows.single()

      assertEquals(TechniqueContent("Squat", emptyList(), listOf("Step")), row().technique)

      // A value entered in the review belongs to the row, not to its technique text.
      viewModel.onEvent(Event.ReviewKgChanged("s:0:0:0", 62.5))
      catalog.current = TextLanguage.RU
      advanceUntilIdle()

      assertEquals(62.5, row().actual?.kg)
      assertEquals("Присед", row().technique?.name)
      assertEquals("Шаг", row().technique?.instructions?.first())
      assertEquals(SYNTHETIC_SOURCE, row().technique?.source)

      catalog.current = TextLanguage.EN
      advanceUntilIdle()

      assertEquals(62.5, row().actual?.kg)
      assertEquals("Squat", row().technique?.name)
      assertEquals("Step", row().technique?.instructions?.first())
      assertEquals(null, row().technique?.source)

      // The debrief was created with one language and is not restarted by the switch.
      assertEquals(1, factory.languages.size)
    }

  @Test
  fun `the exercises of a block follow the app language before any debrief`() =
    runTest(dispatcher) {
      val catalog = LanguageCatalog(TextLanguage.EN)
      val viewModel = viewModel(catalog, LanguageFactory(facts()))
      advanceUntilIdle()

      fun name() = ready(viewModel).blockSheets.single().exercises.single().technique.name

      assertEquals("Squat", name())

      catalog.current = TextLanguage.RU
      advanceUntilIdle()

      assertEquals("Присед", name())
    }

  @Test
  fun `a suggested exercise note is not translated by a language switch`() =
    runTest(dispatcher) {
      val proposed =
        Item(
          null,
          NewExercise("Burpee", MovementPattern.Cardio, emptyList(), "Coach note"),
          1,
          null,
          null,
          null,
          null,
          null,
          null,
          null,
        )
      val block = record.plan.blocks.single()
      val mixed =
        record.copy(
          plan = record.plan.copy(blocks = listOf(block.copy(items = block.items + proposed))),
        )
      val catalog = LanguageCatalog(TextLanguage.EN)
      val viewModel = viewModel(catalog, LanguageFactory(DebriefFacts()), mixed)
      advanceUntilIdle()
      start(viewModel)
      advanceUntilIdle()

      fun suggested() = (ready(viewModel).summary.debrief as DebriefUiState.Review).rows.last()

      assertEquals("Burpee", suggested().technique?.name)
      assertEquals("Coach note", suggested().note)

      catalog.current = TextLanguage.RU
      advanceUntilIdle()

      assertEquals("Burpee", suggested().technique?.name)
      assertEquals("Coach note", suggested().note)
    }

  @Test
  fun `a failed switch retries with backoff without a second language emission`() =
    runTest(dispatcher) {
      val catalog = ScriptedCatalog(TextLanguage.EN)
      val viewModel = viewModel(catalog, LanguageFactory(facts()))
      advanceUntilIdle()
      start(viewModel)
      advanceUntilIdle()

      fun technique() =
        (ready(viewModel).summary.debrief as DebriefUiState.Review).rows.single().technique

      assertEquals("Squat", technique()?.name)

      catalog.failReads = true
      catalog.emit(TextLanguage.RU)
      // A failed read keeps the text it could not replace while waiting for backoff.
      runCurrent()
      assertEquals("Squat", technique()?.name)

      // Reads recover without emitting RU again from the StateFlow language source.
      catalog.failReads = false
      advanceTimeBy(1_000L)
      runCurrent()

      assertEquals("Присед", technique()?.name)
      assertEquals("Шаг", technique()?.instructions?.first())
      assertEquals(SYNTHETIC_SOURCE, technique()?.source)
    }

  @Test
  fun `a newer language during retry backoff cancels the old retry and wins`() =
    runTest(dispatcher) {
      val catalog = ScriptedCatalog(TextLanguage.EN)
      val viewModel = viewModel(catalog, LanguageFactory(facts()))
      advanceUntilIdle()
      start(viewModel)
      advanceUntilIdle()

      fun technique() =
        (ready(viewModel).summary.debrief as DebriefUiState.Review).rows.single().technique

      assertEquals("Squat", technique()?.name)

      val ruReadsBeforeFail = catalog.textReads.count { it == TextLanguage.RU }
      catalog.failReads = true
      catalog.emit(TextLanguage.RU)
      // Initial RU read fails and enters retry backoff.
      advanceTimeBy(500L)
      runCurrent()
      val ruReadsAfterFail = catalog.textReads.count { it == TextLanguage.RU }
      assertEquals(ruReadsBeforeFail + 1, ruReadsAfterFail)

      // Switching back to EN during backoff cancels the RU retry even after reads recover.
      catalog.failReads = false
      catalog.emit(TextLanguage.EN)
      advanceUntilIdle()

      assertEquals("Squat", technique()?.name)
      assertEquals("Step", technique()?.instructions?.first())
      assertEquals(ruReadsAfterFail, catalog.textReads.count { it == TextLanguage.RU })
    }

  @Test
  fun `a partial load read keeps an already applied complete snapshot`() =
    runTest(dispatcher) {
      val catalog = ScriptedCatalog(TextLanguage.EN)
      val workoutGate = CompletableDeferred<Unit>()
      val viewModel = viewModel(catalog, LanguageFactory(facts()), workoutGate = workoutGate)

      // While the workout loads, observeLanguage applies the complete EN snapshot.
      runCurrent()
      // The catalog read during prepareDebrief then fails; the complete snapshot stays.
      catalog.failReads = true
      workoutGate.complete(Unit)
      advanceUntilIdle()

      start(viewModel)
      advanceUntilIdle()

      val technique =
        (ready(viewModel).summary.debrief as DebriefUiState.Review).rows.single().technique
      assertEquals("Squat", technique?.name)
      assertEquals(listOf("Step"), technique?.instructions)
    }

  @Test
  fun `a switch during the first catalog read wins over the load snapshot`() =
    runTest(dispatcher) {
      val catalog = ScriptedCatalog(TextLanguage.EN)
      catalog.firstReadGate = CompletableDeferred()
      val factory = LanguageFactory(facts())
      val viewModel = viewModel(catalog, factory)

      // The load is suspended in its catalog read when the switch arrives.
      runCurrent()
      catalog.emit(TextLanguage.RU)
      runCurrent()
      catalog.firstReadGate?.complete(Unit)
      advanceUntilIdle()

      // The debrief starts after the load; it must already use the switched language.
      start(viewModel)
      advanceUntilIdle()

      val technique =
        (ready(viewModel).summary.debrief as DebriefUiState.Review).rows.single().technique
      assertEquals("Присед", technique?.name)
      assertEquals("Шаг", technique?.instructions?.first())
      // The runner was not started yet, so it takes the language the load settled on.
      assertEquals(listOf(TextLanguage.RU), factory.languages)
    }

  @Test
  fun `a language applied by the load is not mistaken for a handled switch`() =
    runTest(dispatcher) {
      val catalog = ScriptedCatalog(TextLanguage.EN)
      val workoutGate = CompletableDeferred<Unit>()
      val viewModel = viewModel(catalog, LanguageFactory(facts()), workoutGate = workoutGate)

      // The load waits on the workout; the switch to RU fails its catalog read meanwhile.
      runCurrent()
      catalog.failReads = true
      catalog.emit(TextLanguage.RU)
      runCurrent()

      // The load then reads RU successfully and applies it.
      catalog.failReads = false
      workoutGate.complete(Unit)
      advanceUntilIdle()

      start(viewModel)
      advanceUntilIdle()
      fun technique() =
        (ready(viewModel).summary.debrief as DebriefUiState.Review).rows.single().technique
      assertEquals("Присед", technique()?.name)

      // Back to EN: the RU text applied by the load must not hide the switch to EN.
      catalog.emit(TextLanguage.EN)
      advanceUntilIdle()
      assertEquals("Squat", technique()?.name)
    }

  @Test
  fun `a failed load read stays retryable for the same language`() =
    runTest(dispatcher) {
      val catalog = ScriptedCatalog(TextLanguage.EN)
      val workoutGate = CompletableDeferred<Unit>()
      val viewModel = viewModel(catalog, LanguageFactory(facts()), workoutGate = workoutGate)

      // The load waits on the workout; the switch to RU fails its catalog read meanwhile.
      runCurrent()
      catalog.failReads = true
      catalog.emit(TextLanguage.RU)
      runCurrent()

      // The load reads RU too and fails: RU must not count as applied.
      workoutGate.complete(Unit)
      runCurrent()

      // Reads recover; the pending switch retry applies RU without a second emission.
      catalog.failReads = false
      advanceUntilIdle()
      start(viewModel)
      advanceUntilIdle()

      val technique =
        (ready(viewModel).summary.debrief as DebriefUiState.Review).rows.single().technique
      assertEquals("Присед", technique?.name)
    }

  @Test
  fun `a switch away and back applies the language after a failed read`() =
    runTest(dispatcher) {
      val catalog = ScriptedCatalog(TextLanguage.EN)
      val viewModel = viewModel(catalog, LanguageFactory(facts()))
      advanceUntilIdle()
      start(viewModel)
      advanceUntilIdle()

      fun technique() =
        (ready(viewModel).summary.debrief as DebriefUiState.Review).rows.single().technique

      catalog.failReads = true
      catalog.emit(TextLanguage.RU)
      advanceUntilIdle()
      assertEquals("Squat", technique()?.name)

      catalog.failReads = false
      catalog.emit(TextLanguage.EN)
      advanceUntilIdle()
      catalog.emit(TextLanguage.RU)
      advanceUntilIdle()

      assertEquals("Присед", technique()?.name)
    }

  @Test
  fun `a switched language without a local name falls back to the English name`() =
    runTest(dispatcher) {
      // No exercise snapshot: the row's technique comes from the names map alone.
      val catalog = ScriptedCatalog(TextLanguage.EN).apply { exercises = emptyList() }
      val viewModel = viewModel(catalog, LanguageFactory(facts()))
      advanceUntilIdle()
      start(viewModel)
      advanceUntilIdle()

      fun technique() =
        (ready(viewModel).summary.debrief as DebriefUiState.Review).rows.single().technique

      assertEquals("Squat", technique()?.name)

      catalog.appTexts[TextLanguage.RU] =
        ExerciseText("", "Squat English", listOf("Шаг"), TextLanguage.RU)
      catalog.emit(TextLanguage.RU)
      advanceUntilIdle()

      assertEquals("Squat English", technique()?.name)
    }
}

/**
 * Catalog with scripted language emissions and reads. Emissions go through a [MutableStateFlow],
 * matching the distinct language updates of the production source. Reads can fail or wait for
 * [firstReadGate].
 */
private class ScriptedCatalog(
  initial: TextLanguage,
  var exercises: List<Exercise> =
    listOf(
      Exercise(
        ExerciseId("synthetic_rpe"),
        "Squat",
        MovementPattern.Squat,
        listOf(Equipment.Bodyweight),
        instructions = listOf("Step"),
      ),
    ),
) : CatalogRepository {
  private val selected = MutableStateFlow(initial)
  private var reads = 0

  var current: TextLanguage = initial
  var failReads = false
  val textReads = mutableListOf<TextLanguage>()

  /** When set, the first catalog read waits for it; later reads pass. */
  var firstReadGate: CompletableDeferred<Unit>? = null

  val appTexts =
    mutableMapOf(
      TextLanguage.EN to ExerciseText("", "Squat", listOf("Step"), TextLanguage.EN),
      TextLanguage.RU to
        ExerciseText("Присед", "Squat", listOf("Шаг"), TextLanguage.RU, SYNTHETIC_SOURCE),
    )

  fun emit(language: TextLanguage) {
    current = language
    selected.value = language
  }

  override fun language(): TextLanguage = current

  override fun observeLanguage(): Flow<TextLanguage> = selected

  override fun observeAll(): Flow<List<Exercise>> = flowOf(exercises)

  override suspend fun all(): List<Exercise> = read { exercises }

  override suspend fun texts(language: TextLanguage): Map<String, ExerciseText> {
    textReads += language
    return read { mapOf("synthetic_rpe" to appTexts.getValue(language)) }
  }

  private suspend fun <T> read(value: () -> T): T {
    if (reads++ == 0) firstReadGate?.await()
    if (failReads) throw IOException("synthetic catalog failure")
    return value()
  }

  override suspend fun custom(): List<Exercise> = emptyList()

  override suspend fun addCustom(newExercise: NewExercise): ExerciseId =
    ExerciseId("custom_synthetic")

  override suspend fun replaceCustom(exercises: List<Exercise>) = Unit
}
