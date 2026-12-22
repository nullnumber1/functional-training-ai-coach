package com.nullnumber1.aifit.features.summary.vm

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.ai.usecase.DebriefExtraction
import com.nullnumber1.aifit.core.ai.usecase.DebriefRunner
import com.nullnumber1.aifit.core.ai.usecase.DebriefRunnerFactory
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.model.ExerciseText
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.MetconResult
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

/** A debrief request that has to wait for the exercise names of a new app language (#668). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class SummaryDebriefRequestLanguageTest {
  private val dispatcher = StandardTestDispatcher()
  private val appScope = CoroutineScope(dispatcher)
  private val selected = LanguageCatalog(TextLanguage.EN)
  private val catalog = GatedCatalog(selected)
  private val factory = RecordingFactory()

  @Before fun setUp() = Dispatchers.setMain(dispatcher)

  @After
  fun tearDown() {
    appScope.cancel()
    Dispatchers.resetMain()
  }

  @Test
  fun `a switch while the names are read wins over the language of the tap`() =
    runTest(dispatcher) {
      val viewModel = opened()
      val gate = CompletableDeferred<Unit>()
      catalog.gate = gate
      selected.current = TextLanguage.RU
      viewModel.onEvent(Event.Continue)
      advanceUntilIdle()

      selected.current = TextLanguage.EN
      advanceUntilIdle()
      gate.complete(Unit)
      advanceUntilIdle()

      assertEquals(listOf(SentDebrief(TextLanguage.EN, "Squat", NOTE)), factory.sent)
    }

  @Test
  fun `a note edited while the names are read goes with the request`() =
    runTest(dispatcher) {
      val viewModel = opened()
      val gate = CompletableDeferred<Unit>()
      catalog.gate = gate
      selected.current = TextLanguage.RU
      viewModel.onEvent(Event.Continue)
      advanceUntilIdle()

      viewModel.onEvent(Event.HowItWentChanged(EDITED_NOTE))
      gate.complete(Unit)
      advanceUntilIdle()

      assertEquals(listOf(SentDebrief(TextLanguage.RU, "Присед", EDITED_NOTE)), factory.sent)
    }

  @Test
  fun `unreadable names keep the last snapshot and the next request takes the new ones`() =
    runTest(dispatcher) {
      val viewModel = opened()
      catalog.failReads = true
      selected.current = TextLanguage.RU
      advanceUntilIdle()
      viewModel.onEvent(Event.Continue)
      advanceUntilIdle()

      catalog.failReads = false
      viewModel.onEvent(Event.Retry)
      advanceUntilIdle()

      assertEquals(
        listOf(
          SentDebrief(TextLanguage.RU, "Squat", NOTE),
          SentDebrief(TextLanguage.RU, "Присед", NOTE),
        ),
        factory.sent,
      )
    }

  private fun TestScope.opened(): SummaryViewModel {
    val viewModel =
      SummaryViewModel(
        workoutId = SummaryPreviewFixtures.record.id,
        workouts = SummaryPreviewFixtures.workouts,
        journal = SummaryPreviewFixtures.journal,
        clock = Clock.System,
        zone = ZoneId.of("UTC"),
        savedStateHandle = SavedStateHandle(),
        appScope = appScope,
        dictation = FakeDictation(),
        speechModels = FakeSpeechModels(),
        debriefRunnerFactory = factory,
        catalog = catalog,
      )
    advanceUntilIdle()
    viewModel.onEvent(Event.EffortChanged(7))
    viewModel.onEvent(Event.HowItWentChanged(NOTE))
    return viewModel
  }

  private data class SentDebrief(val language: TextLanguage, val name: String?, val note: String)

  /** Records what each request would tell the provider and fails it as offline. */
  private class RecordingFactory : DebriefRunnerFactory {
    val sent = mutableListOf<SentDebrief>()

    override fun create(
      plan: WorkoutPlan,
      metconDrafts: List<MetconResult>,
      runElapsedSec: Int?,
      language: TextLanguage,
      exerciseNames: Map<String, String>,
    ): DebriefRunner = DebriefRunner { exchange ->
      sent += SentDebrief(language, exerciseNames["synthetic_rpe"], exchange.text)
      DebriefExtraction.Failed(AiFailureKind.Offline)
    }
  }

  /** Text reads wait for [gate] or fail; everything else comes from [source]. */
  private class GatedCatalog(private val source: LanguageCatalog) : CatalogRepository by source {
    var gate: CompletableDeferred<Unit>? = null
    var failReads = false

    override suspend fun texts(language: TextLanguage): Map<String, ExerciseText> {
      gate?.await()
      if (failReads) throw IOException("synthetic catalog failure")
      return source.texts(language)
    }
  }

  private companion object {
    const val NOTE = "Two sets of squats."
    const val EDITED_NOTE = "Three sets of squats."
  }
}
