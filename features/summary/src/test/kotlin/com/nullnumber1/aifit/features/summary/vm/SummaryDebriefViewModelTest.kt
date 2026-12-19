package com.nullnumber1.aifit.features.summary.vm

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import com.nullnumber1.aifit.core.ai.debrief.DebriefExchange
import com.nullnumber1.aifit.core.ai.debrief.DebriefTurn
import com.nullnumber1.aifit.core.ai.debrief.MissingField
import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.ai.usecase.CoachJournalUpdater
import com.nullnumber1.aifit.core.ai.usecase.DebriefExtraction
import com.nullnumber1.aifit.core.ai.usecase.DebriefRunner
import com.nullnumber1.aifit.core.ai.usecase.DebriefRunnerFactory
import com.nullnumber1.aifit.core.ai.usecase.JournalOutcome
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
import com.nullnumber1.aifit.core.model.Source
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.DebriefFacts
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.ui.technique.TechniqueContent
import com.nullnumber1.aifit.features.summary.DebriefUiState
import com.nullnumber1.aifit.features.summary.ReviewTitle
import com.nullnumber1.aifit.features.summary.ReviewValues
import com.nullnumber1.aifit.features.summary.SummaryReducer.Event
import java.io.IOException
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class SummaryDebriefViewModelTest {
  private val dispatcher = StandardTestDispatcher()
  private val appDispatcher = StandardTestDispatcher()
  private val appScope = CoroutineScope(appDispatcher)

  @Before fun setUp() = Dispatchers.setMain(dispatcher)

  @After
  fun tearDown() {
    appScope.cancel()
    Dispatchers.resetMain()
  }

  private class ScriptedFactory(
    private val answer: (DebriefExchange) -> DebriefExtraction,
  ) : DebriefRunnerFactory {
    val exchanges = mutableListOf<DebriefExchange>()
    val languages = mutableListOf<TextLanguage>()
    val observedNames = mutableListOf<Map<String, String>>()

    override fun create(
      plan: WorkoutPlan,
      metconDrafts: List<MetconResult>,
      runElapsedSec: Int?,
      language: TextLanguage,
      exerciseNames: Map<String, String>,
    ): DebriefRunner {
      languages += language
      observedNames += exerciseNames
      return DebriefRunner { exchange ->
        exchanges += exchange
        answer(exchange)
      }
    }
  }

  private class DebriefWorkouts(
    private val record: WorkoutRecord,
    private val log: MutableList<String>,
  ) : WorkoutRepository by SummaryPreviewFixtures.workouts {
    val facts = mutableListOf<DebriefFacts>()
    val completions = mutableListOf<Pair<Feedback, Instant>>()
    val pending = mutableListOf<Pair<Feedback, Instant>>()

    override suspend fun get(id: String): WorkoutRecord? = record.takeIf { it.id == id }

    override suspend fun saveDebriefFacts(id: String, facts: DebriefFacts) {
      this.facts += facts
      log += "facts"
    }

    override suspend fun complete(id: String, feedback: Feedback, at: Instant) {
      log += "complete"
      completions += feedback to at
    }

    override suspend fun completePendingDebrief(id: String, feedback: Feedback, at: Instant) {
      log += "pending"
      pending += feedback to at
    }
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

  private fun facts(kg: Double? = 60.0) =
    DebriefFacts(setLogs = listOf(SetLog(0, 0, 0, kg, 8, null, true)))

  private fun viewModel(
    workouts: DebriefWorkouts,
    factory: DebriefRunnerFactory,
    log: MutableList<String> = mutableListOf(),
    catalog: CatalogRepository? = null,
  ): SummaryViewModel =
    SummaryViewModel(
      record.id,
      workouts,
      CoachJournalUpdater {
        log += "journal"
        JournalOutcome.NotDue
      },
      DebriefClock(COMPLETED_AT),
      ZoneId.of("UTC"),
      SavedStateHandle(),
      appScope,
      FakeDictation(),
      FakeSpeechModels(),
      factory,
      catalog = catalog,
    )

  private fun ready(viewModel: SummaryViewModel): SummaryVmUiState.Ready =
    viewModel.state.value as SummaryVmUiState.Ready

  private fun start(viewModel: SummaryViewModel) {
    viewModel.onEvent(Event.EffortChanged(7))
    viewModel.onEvent(Event.HowItWentChanged("One set done at 60 kg."))
    viewModel.onEvent(Event.Continue)
  }

  @Test
  fun `full debrief in one turn saves facts before it completes`() =
    runTest(dispatcher) {
      val log = mutableListOf<String>()
      val workouts = DebriefWorkouts(record, log)
      val factory = ScriptedFactory { DebriefExtraction.Extracted(facts(), null, emptyList()) }
      val viewModel = viewModel(workouts, factory, log)
      advanceUntilIdle()

      start(viewModel)
      advanceUntilIdle()
      val review = ready(viewModel).summary.debrief as DebriefUiState.Review
      assertEquals(1, review.rows.size)
      assertEquals(60.0, review.rows.single().actual?.kg)

      viewModel.onEvent(Event.Save)
      advanceUntilIdle()
      appDispatcher.scheduler.advanceUntilIdle()

      assertEquals(listOf("facts", "complete", "journal"), log)
      assertEquals(facts().setLogs, workouts.facts.single().setLogs)
      assertEquals(7, workouts.completions.single().first.effort)
      viewModel.events.test {
        assertEquals(SummaryNavigation.Done, awaitItem())
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `one follow-up resends the whole exchange`() =
    runTest(dispatcher) {
      val log = mutableListOf<String>()
      val workouts = DebriefWorkouts(record, log)
      val factory = ScriptedFactory { exchange ->
        if (exchange.turns.isEmpty()) {
          DebriefExtraction.Extracted(
            DebriefFacts(),
            "How much weight?",
            listOf(MissingField(0, 0, 0, "kg")),
          )
        } else {
          DebriefExtraction.Extracted(facts(62.5), null, emptyList())
        }
      }
      val viewModel = viewModel(workouts, factory, log)
      advanceUntilIdle()

      start(viewModel)
      advanceUntilIdle()
      val question = ready(viewModel).summary.debrief as DebriefUiState.Question
      assertEquals("How much weight?", question.text)

      viewModel.onEvent(Event.DebriefAnswerChanged("62.5 kg"))
      viewModel.onEvent(Event.SendAnswer)
      advanceUntilIdle()

      assertTrue(ready(viewModel).summary.debrief is DebriefUiState.Review)
      assertEquals(2, factory.exchanges.size)
      assertEquals(
        DebriefTurn("How much weight?", "62.5 kg"),
        factory.exchanges[1].turns.single(),
      )
    }

  @Test
  fun `enough after the first question reviews known fields`() =
    runTest(dispatcher) {
      val log = mutableListOf<String>()
      val workouts = DebriefWorkouts(record, log)
      val factory = ScriptedFactory {
        DebriefExtraction.Extracted(
          DebriefFacts(),
          "How much weight?",
          listOf(MissingField(0, 0, 0, "kg")),
        )
      }
      val viewModel = viewModel(workouts, factory, log)
      advanceUntilIdle()

      start(viewModel)
      advanceUntilIdle()
      viewModel.onEvent(Event.Enough)
      advanceUntilIdle()

      val review = ready(viewModel).summary.debrief as DebriefUiState.Review
      assertEquals(null, review.rows.single().actual?.kg)
      assertEquals(1, factory.exchanges.size)
    }

  @Test
  fun `a missing weight can be entered after Enough and saved`() =
    runTest(dispatcher) {
      val log = mutableListOf<String>()
      val workouts = DebriefWorkouts(record, log)
      val factory = ScriptedFactory {
        DebriefExtraction.Extracted(
          facts(kg = null),
          "How much weight?",
          listOf(MissingField(0, 0, 0, "kg")),
        )
      }
      val viewModel = viewModel(workouts, factory, log)
      advanceUntilIdle()

      start(viewModel)
      advanceUntilIdle()
      viewModel.onEvent(Event.Enough)
      advanceUntilIdle()
      val review = ready(viewModel).summary.debrief as DebriefUiState.Review
      assertEquals(null, review.rows.single().actual?.kg)
      assertTrue(review.rows.single().editableKg)

      viewModel.onEvent(Event.ReviewKgChanged("s:0:0:0", 62.5))
      viewModel.onEvent(Event.Save)
      advanceUntilIdle()

      assertEquals(62.5, workouts.facts.single().setLogs.single().kg)
      assertEquals(listOf("facts", "complete"), log.take(2))
    }

  @Test
  fun `a kg tap after a row edit wins on save`() =
    runTest(dispatcher) {
      val log = mutableListOf<String>()
      val workouts = DebriefWorkouts(record, log)
      val factory = ScriptedFactory {
        DebriefExtraction.Extracted(DebriefFacts(), null, emptyList())
      }
      val viewModel = viewModel(workouts, factory, log)
      advanceUntilIdle()

      start(viewModel)
      advanceUntilIdle()
      var review = ready(viewModel).summary.debrief as DebriefUiState.Review
      assertEquals(null, review.rows.single().actual)

      // A row edit creates the fact; a later inline kg tap must survive it.
      viewModel.onEvent(
        Event.ReviewRowEdited("s:0:0:0", ReviewValues(reps = 6, done = true)),
      )
      review = ready(viewModel).summary.debrief as DebriefUiState.Review
      assertEquals(true, review.rows.single().editableKg)
      viewModel.onEvent(Event.ReviewKgChanged("s:0:0:0", 62.5))
      viewModel.onEvent(Event.Save)
      advanceUntilIdle()

      val saved = workouts.facts.single().setLogs.single()
      assertEquals(62.5, saved.kg)
      assertEquals(6, saved.reps)
    }

  @Test
  fun `an editor save after a kg tap wins on save`() =
    runTest(dispatcher) {
      val log = mutableListOf<String>()
      val workouts = DebriefWorkouts(record, log)
      val factory = ScriptedFactory { DebriefExtraction.Extracted(facts(), null, emptyList()) }
      val viewModel = viewModel(workouts, factory, log)
      advanceUntilIdle()

      start(viewModel)
      advanceUntilIdle()
      val review = ready(viewModel).summary.debrief as DebriefUiState.Review
      assertTrue(review.rows.single().editableKg)
      viewModel.onEvent(Event.ReviewKgChanged("s:0:0:0", 62.5))
      viewModel.onEvent(
        Event.ReviewRowEdited("s:0:0:0", ReviewValues(kg = 70.0, reps = 6, done = true)),
      )
      viewModel.onEvent(Event.Save)
      advanceUntilIdle()

      val saved = workouts.facts.single().setLogs.single()
      assertEquals(70.0, saved.kg)
      assertEquals(6, saved.reps)
    }

  @Test
  fun `clearing an extracted weight in review saves it as cleared`() =
    runTest(dispatcher) {
      val log = mutableListOf<String>()
      val workouts = DebriefWorkouts(record, log)
      val factory = ScriptedFactory { DebriefExtraction.Extracted(facts(60.0), null, emptyList()) }
      val viewModel = viewModel(workouts, factory, log)
      advanceUntilIdle()

      start(viewModel)
      advanceUntilIdle()
      viewModel.onEvent(Event.ReviewKgChanged("s:0:0:0", null))
      val review = ready(viewModel).summary.debrief as DebriefUiState.Review
      assertEquals(null, review.rows.single().actual?.kg)

      viewModel.onEvent(Event.Save)
      advanceUntilIdle()

      assertEquals(null, workouts.facts.single().setLogs.single().kg)
    }

  @Test
  fun `an RPE weight edited in review is saved`() =
    runTest(dispatcher) {
      val log = mutableListOf<String>()
      val workouts = DebriefWorkouts(record, log)
      val factory = ScriptedFactory { DebriefExtraction.Extracted(facts(60.0), null, emptyList()) }
      val viewModel = viewModel(workouts, factory, log)
      advanceUntilIdle()

      start(viewModel)
      advanceUntilIdle()
      viewModel.onEvent(Event.ReviewKgChanged("s:0:0:0", 62.5))
      val review = ready(viewModel).summary.debrief as DebriefUiState.Review
      assertEquals(62.5, review.rows.single().actual?.kg)

      viewModel.onEvent(Event.Save)
      advanceUntilIdle()
      assertEquals(62.5, workouts.facts.single().setLogs.single().kg)
    }

  @Test
  fun `a failed send offers retry and saving without details`() =
    runTest(dispatcher) {
      val log = mutableListOf<String>()
      val workouts = DebriefWorkouts(record, log)
      var calls = 0
      val factory = ScriptedFactory {
        calls++
        if (calls == 1) {
          DebriefExtraction.Failed(AiFailureKind.Offline)
        } else {
          DebriefExtraction.Extracted(facts(), null, emptyList())
        }
      }
      val viewModel = viewModel(workouts, factory, log)
      advanceUntilIdle()

      start(viewModel)
      advanceUntilIdle()
      assertEquals(
        AiFailureKind.Offline,
        (ready(viewModel).summary.debrief as DebriefUiState.Failed).kind,
      )

      viewModel.onEvent(Event.Retry)
      advanceUntilIdle()
      assertTrue(ready(viewModel).summary.debrief is DebriefUiState.Review)
      assertEquals(2, calls)
    }

  @Test
  fun `save without details completes as a pending debrief`() =
    runTest(dispatcher) {
      val log = mutableListOf<String>()
      val workouts = DebriefWorkouts(record, log)
      val factory = ScriptedFactory { DebriefExtraction.Failed(AiFailureKind.Offline) }
      val viewModel = viewModel(workouts, factory, log)
      advanceUntilIdle()

      start(viewModel)
      advanceUntilIdle()
      viewModel.onEvent(Event.SaveWithoutDetails)
      advanceUntilIdle()
      appDispatcher.scheduler.advanceUntilIdle()

      assertEquals(listOf("pending", "journal"), log)
      assertTrue(workouts.facts.isEmpty())
      assertEquals(1, workouts.pending.size)
      assertEquals("One set done at 60 kg.", workouts.pending.single().first.howItWent)
      viewModel.events.test {
        assertEquals(SummaryNavigation.Done, awaitItem())
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `save without details keeps the follow-up question and answer`() =
    runTest(dispatcher) {
      val log = mutableListOf<String>()
      val workouts = DebriefWorkouts(record, log)
      var calls = 0
      val factory = ScriptedFactory {
        calls++
        if (calls == 1) {
          DebriefExtraction.Extracted(
            DebriefFacts(),
            "How much weight?",
            listOf(MissingField(0, 0, 0, "kg")),
          )
        } else {
          DebriefExtraction.Failed(AiFailureKind.Offline)
        }
      }
      val viewModel = viewModel(workouts, factory, log)
      advanceUntilIdle()

      start(viewModel)
      advanceUntilIdle()
      viewModel.onEvent(Event.DebriefAnswerChanged("62.5 kg"))
      viewModel.onEvent(Event.SendAnswer)
      advanceUntilIdle()
      assertTrue(ready(viewModel).summary.debrief is DebriefUiState.Failed)

      viewModel.onEvent(Event.SaveWithoutDetails)
      advanceUntilIdle()

      assertEquals(
        """
        One set done at 60 kg.

        How much weight?

        62.5 kg
        """
          .trimIndent(),
        workouts.pending.single().first.howItWent,
      )
    }

  @Test
  fun `block and run edits are written on save`() =
    runTest(dispatcher) {
      val timer = TimerSpec(null, null, null, null, null, null)
      val mixed =
        record.copy(
          plan =
            WorkoutPlan(
              "Mixed session",
              "Synthetic rationale.",
              30,
              listOf(
                Block(BlockKind.Metcon, BlockFormat.ForTime, timer, emptyList(), null),
                Block(
                  BlockKind.Metcon,
                  BlockFormat.Sets,
                  timer,
                  listOf(
                    Item("outdoor_run", null, 1, null, null, 400, null, null, null, null),
                  ),
                  null,
                ),
              ),
            ),
        )
      val log = mutableListOf<String>()
      val workouts = DebriefWorkouts(mixed, log)
      val factory = ScriptedFactory {
        DebriefExtraction.Extracted(DebriefFacts(), null, emptyList())
      }
      val viewModel = viewModel(workouts, factory, log)
      advanceUntilIdle()

      start(viewModel)
      advanceUntilIdle()
      assertEquals(2, (ready(viewModel).summary.debrief as DebriefUiState.Review).rows.size)
      viewModel.onEvent(
        Event.ReviewRowEdited("b:0", ReviewValues(rounds = 5, extraReps = 7, done = true)),
      )
      viewModel.onEvent(
        Event.ReviewRowEdited(
          "s:1:0:0",
          ReviewValues(distanceM = 402.0, timeSec = 95, done = true),
        ),
      )
      viewModel.onEvent(Event.Save)
      advanceUntilIdle()

      val facts = workouts.facts.single()
      assertEquals(MetconResult(0, 5, 7, null, false), facts.metconResults.single())
      assertEquals(402.0, facts.setLogs.single().distanceM)
      assertEquals(95, facts.setLogs.single().timeSec)
    }

  @Test
  fun `no key completes as pending without asking questions`() =
    runTest(dispatcher) {
      val log = mutableListOf<String>()
      val workouts = DebriefWorkouts(record, log)
      val factory = ScriptedFactory { DebriefExtraction.NotConfigured }
      val viewModel = viewModel(workouts, factory, log)
      advanceUntilIdle()

      start(viewModel)
      advanceUntilIdle()
      appDispatcher.scheduler.advanceUntilIdle()

      assertEquals(listOf("pending", "journal"), log)
      assertEquals(1, factory.exchanges.size)
      viewModel.events.test {
        assertEquals(SummaryNavigation.Done, awaitItem())
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `at most three follow-ups are sent`() =
    runTest(dispatcher) {
      val log = mutableListOf<String>()
      val workouts = DebriefWorkouts(record, log)
      val factory = ScriptedFactory {
        DebriefExtraction.Extracted(
          facts(),
          "How much weight?",
          listOf(MissingField(0, 0, 0, "kg")),
        )
      }
      val viewModel = viewModel(workouts, factory, log)
      advanceUntilIdle()

      start(viewModel)
      advanceUntilIdle()
      repeat(3) {
        viewModel.onEvent(Event.DebriefAnswerChanged("60 kg"))
        viewModel.onEvent(Event.SendAnswer)
        advanceUntilIdle()
      }

      assertTrue(ready(viewModel).summary.debrief is DebriefUiState.Review)
      assertEquals(4, factory.exchanges.size)
      assertEquals(3, factory.exchanges.last().turns.size)
    }

  @Test
  fun `a failed catalog read keeps the debrief usable with a label fallback`() =
    runTest(dispatcher) {
      val log = mutableListOf<String>()
      val workouts = DebriefWorkouts(record, log)
      val factory = ScriptedFactory { DebriefExtraction.Extracted(facts(), null, emptyList()) }
      val viewModel = viewModel(workouts, factory, log, catalog = FailingCatalog)
      advanceUntilIdle()

      assertTrue(ready(viewModel).summary.debrief is DebriefUiState.Idle)
      start(viewModel)
      advanceUntilIdle()

      val review = ready(viewModel).summary.debrief as DebriefUiState.Review
      // The id survives a failed catalog read; the composition falls back to the unknown label.
      assertEquals(ReviewTitle.Catalog("synthetic_rpe"), review.rows.single().title)
    }

  @Test
  fun `a failing exercise snapshot keeps the names already resolved from text`() =
    runTest(dispatcher) {
      val catalog = NamesOnlyCatalog
      val factory = ScriptedFactory { DebriefExtraction.Extracted(facts(), null, emptyList()) }
      val viewModel =
        viewModel(DebriefWorkouts(record, mutableListOf()), factory, catalog = catalog)
      advanceUntilIdle()
      start(viewModel)
      advanceUntilIdle()

      val review = ready(viewModel).summary.debrief as DebriefUiState.Review
      assertEquals(ReviewTitle.Catalog("synthetic_rpe"), review.rows.single().title)
      assertEquals(
        TechniqueContent(
          "Squat",
          emptyList(),
          emptyList(),
        ),
        review.rows.single().technique,
      )
    }

  @Test
  fun `the debrief follows the app language at the moment the summary opens`() =
    runTest(dispatcher) {
      val catalog = LanguageCatalog(TextLanguage.RU)
      val factory = ScriptedFactory { DebriefExtraction.Extracted(facts(), null, emptyList()) }
      viewModel(DebriefWorkouts(record, mutableListOf()), factory, catalog = catalog)
      advanceUntilIdle()

      // A language switch in settings without a restart reaches the next opened summary.
      catalog.current = TextLanguage.EN
      viewModel(DebriefWorkouts(record, mutableListOf()), factory, catalog = catalog)
      advanceUntilIdle()

      assertEquals(listOf(TextLanguage.RU, TextLanguage.EN), factory.languages)
      assertEquals(
        listOf(mapOf("synthetic_rpe" to "Присед"), mapOf("synthetic_rpe" to "Squat")),
        factory.observedNames,
      )
    }

  @Test
  fun `a technique opened in English keeps the English name and steps`() =
    runTest(dispatcher) {
      val factory = ScriptedFactory { DebriefExtraction.Extracted(facts(), null, emptyList()) }
      val viewModel =
        viewModel(
          DebriefWorkouts(record, mutableListOf()),
          factory,
          catalog = LanguageCatalog(TextLanguage.EN),
        )
      advanceUntilIdle()
      start(viewModel)
      advanceUntilIdle()

      val review = ready(viewModel).summary.debrief as DebriefUiState.Review
      assertEquals(
        TechniqueContent("Squat", emptyList(), listOf("Step")),
        review.rows.single().technique,
      )
    }

  @Test
  fun `a technique opened in Russian keeps the Russian name and steps`() =
    runTest(dispatcher) {
      val factory = ScriptedFactory { DebriefExtraction.Extracted(facts(), null, emptyList()) }
      val viewModel =
        viewModel(
          DebriefWorkouts(record, mutableListOf()),
          factory,
          catalog = LanguageCatalog(TextLanguage.RU),
        )
      advanceUntilIdle()
      start(viewModel)
      advanceUntilIdle()

      val review = ready(viewModel).summary.debrief as DebriefUiState.Review
      assertEquals(
        TechniqueContent(
          "Присед",
          emptyList(),
          listOf("Шаг"),
          "Squat",
          SYNTHETIC_SOURCE,
        ),
        review.rows.single().technique,
      )
    }

  @Test
  fun `a technique in review follows the app language while entered kg stays`() =
    runTest(dispatcher) {
      val catalog = LanguageCatalog(TextLanguage.EN)
      val factory = ScriptedFactory { DebriefExtraction.Extracted(facts(), null, emptyList()) }
      val viewModel =
        viewModel(DebriefWorkouts(record, mutableListOf()), factory, catalog = catalog)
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
      val factory = ScriptedFactory {
        DebriefExtraction.Extracted(DebriefFacts(), null, emptyList())
      }
      val viewModel = viewModel(DebriefWorkouts(mixed, mutableListOf()), factory, catalog = catalog)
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
}

private object NamesOnlyCatalog : CatalogRepository {
  override fun observeAll(): Flow<List<Exercise>> = flowOf(emptyList())

  override suspend fun all(): List<Exercise> = throw IOException("synthetic snapshot failure")

  override suspend fun custom(): List<Exercise> = emptyList()

  override suspend fun addCustom(newExercise: NewExercise): ExerciseId =
    ExerciseId("custom_synthetic")

  override suspend fun replaceCustom(exercises: List<Exercise>) = Unit

  override suspend fun texts(language: TextLanguage): Map<String, ExerciseText> =
    mapOf(
      "synthetic_rpe" to
        ExerciseText("Squat", "Squat", listOf("Brace your core."), TextLanguage.EN),
    )
}

private val SYNTHETIC_SOURCE = Source("Synthetic source", "", "")

/** Two distinct text snapshots: identical text in both languages could hide a locale regression. */
private class LanguageCatalog(initial: TextLanguage) : CatalogRepository {
  /** The language selected in settings; the ViewModel follows it through observeLanguage. */
  private val selected = MutableStateFlow(initial)

  var current: TextLanguage
    get() = selected.value
    set(value) {
      selected.value = value
    }

  private val exercise =
    Exercise(
      ExerciseId("synthetic_rpe"),
      "Squat",
      MovementPattern.Squat,
      listOf(Equipment.Bodyweight),
      instructions = listOf("Step"),
    )

  override fun language(): TextLanguage = current

  override fun observeLanguage(): Flow<TextLanguage> = selected

  override suspend fun texts(language: TextLanguage): Map<String, ExerciseText> =
    mapOf(
      "synthetic_rpe" to
        ExerciseText(
          nameLocal = if (language == TextLanguage.RU) "Присед" else "",
          nameEnglish = "Squat",
          steps = listOf(if (language == TextLanguage.RU) "Шаг" else "Step"),
          stepsLanguage = language,
          source = if (language == TextLanguage.RU) SYNTHETIC_SOURCE else null,
        ),
    )

  override fun observeAll(): Flow<List<Exercise>> = flowOf(listOf(exercise))

  override suspend fun all(): List<Exercise> = listOf(exercise)

  override suspend fun custom(): List<Exercise> = emptyList()

  override suspend fun addCustom(newExercise: NewExercise): ExerciseId =
    ExerciseId("custom_synthetic")

  override suspend fun replaceCustom(exercises: List<Exercise>) = Unit
}

private object FailingCatalog : CatalogRepository {
  override fun observeAll(): Flow<List<Exercise>> = flowOf(emptyList())

  override suspend fun all(): List<Exercise> = throw IOException("synthetic catalog failure")

  override suspend fun custom(): List<Exercise> = emptyList()

  override suspend fun addCustom(newExercise: NewExercise): ExerciseId =
    ExerciseId("custom_synthetic")

  override suspend fun replaceCustom(exercises: List<Exercise>) = Unit
}

private class DebriefClock(private val instant: Instant) : Clock {
  override fun now(): Instant = instant
}

private val COMPLETED_AT = Instant.fromEpochMilliseconds(1_796_000_300_000L)
