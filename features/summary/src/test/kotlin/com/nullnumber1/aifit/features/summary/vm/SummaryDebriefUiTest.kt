package com.nullnumber1.aifit.features.summary.vm

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ai.usecase.CoachJournalUpdater
import com.nullnumber1.aifit.core.ai.usecase.DebriefExtraction
import com.nullnumber1.aifit.core.ai.usecase.DebriefRunner
import com.nullnumber1.aifit.core.ai.usecase.DebriefRunnerFactory
import com.nullnumber1.aifit.core.ai.usecase.JournalOutcome
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.DebriefFacts
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.summary.R
import com.nullnumber1.aifit.features.summary.ReviewEditors
import com.nullnumber1.aifit.features.summary.SummaryReducer.Event
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A synthetic extraction result: one RPE set with no reported values. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SummaryDebriefUiTest {
  @get:Rule val compose = createComposeRule()

  private val appScope = CoroutineScope(Dispatchers.Unconfined)

  @After
  fun tearDown() {
    appScope.cancel()
  }

  private val record: WorkoutRecord =
    SummaryPreviewFixtures.record.copy(
      plan =
        WorkoutPlan(
          "RPE session",
          "Synthetic rationale.",
          30,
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

  private class EditingWorkouts(private val workoutRecord: WorkoutRecord) :
    WorkoutRepository by SummaryPreviewFixtures.workouts {
    val facts = mutableListOf<DebriefFacts>()

    override suspend fun get(id: String): WorkoutRecord? = workoutRecord.takeIf { it.id == id }

    override suspend fun saveDebriefFacts(id: String, facts: DebriefFacts) {
      this.facts += facts
    }
  }

  private object NotRecordedAi : DebriefRunnerFactory {
    override fun create(
      plan: WorkoutPlan,
      metconDrafts: List<MetconResult>,
      runElapsedSec: Int?,
      language: TextLanguage,
      exerciseNames: Map<String, String>,
    ): DebriefRunner = DebriefRunner {
      DebriefExtraction.Extracted(DebriefFacts(), null, emptyList())
    }
  }

  @Test
  fun `an RPE set edited in review is written when Save is tapped`() {
    val workouts = EditingWorkouts(record)
    val viewModel =
      SummaryViewModel(
        workoutId = record.id,
        workouts = workouts,
        journal = CoachJournalUpdater { JournalOutcome.NotDue },
        clock = Clock.System,
        zone = ZoneId.of("UTC"),
        savedStateHandle = SavedStateHandle(),
        appScope = appScope,
        dictation = FakeDictation(),
        speechModels = FakeSpeechModels(),
        debriefRunnerFactory = NotRecordedAi,
      )
    compose.setContent { AppTheme { Surface { SummaryRoute(viewModel, onDone = {}) } } }
    compose.waitForIdle()
    compose.runOnIdle {
      viewModel.onEvent(Event.EffortChanged(7))
      viewModel.onEvent(Event.HowItWentChanged("One RPE set."))
      viewModel.onEvent(Event.Continue)
    }
    compose.waitForIdle()

    val rowTag = "summary-review-row-s:0:0:0"
    compose.onNodeWithText(label(R.string.summary_debrief_not_recorded)).assertExists()
    compose.onNodeWithTag(rowTag).performScrollTo().performClick()
    compose.waitForIdle()
    compose.onNodeWithTag(ReviewEditors.REPS).performTextReplacement("6")
    compose.onNodeWithTag(ReviewEditors.KG).performTextReplacement("62.5")
    compose.onNodeWithTag(ReviewEditors.SAVE).performClick()
    compose.waitForIdle()
    compose.onNodeWithText(label(R.string.summary_debrief_not_recorded)).assertDoesNotExist()

    compose.onNodeWithText(label(R.string.summary_save)).performClick()
    compose.waitForIdle()

    val log = workouts.facts.single().setLogs.single()
    assertEquals(62.5, log.kg)
    assertEquals(6, log.reps)
    assertTrue(log.done)
  }

  private fun label(id: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id)
}
