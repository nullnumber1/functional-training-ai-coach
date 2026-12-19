package com.nullnumber1.aifit.features.summary.vm

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ai.usecase.DebriefExtraction
import com.nullnumber1.aifit.core.ai.usecase.DebriefRunner
import com.nullnumber1.aifit.core.ai.usecase.DebriefRunnerFactory
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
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
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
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

  private class LanguageWorkouts(private val record: WorkoutRecord) :
    WorkoutRepository by SummaryPreviewFixtures.workouts {
    override suspend fun get(id: String): WorkoutRecord? = record.takeIf { it.id == id }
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
    catalog: LanguageCatalog,
    factory: DebriefRunnerFactory,
    workout: WorkoutRecord = record,
  ): SummaryViewModel =
    SummaryViewModel(
      workout.id,
      LanguageWorkouts(workout),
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
}
