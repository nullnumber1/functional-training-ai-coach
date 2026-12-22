package com.nullnumber1.aifit.features.summary.acceptance

import android.content.res.Configuration
import androidx.activity.compose.LocalActivityResultRegistryOwner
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
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ai.usecase.CoachJournalUpdater
import com.nullnumber1.aifit.core.ai.usecase.JournalOutcome
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.summary.SummaryReducer.Event
import com.nullnumber1.aifit.features.summary.vm.FakeDictation
import com.nullnumber1.aifit.features.summary.vm.FakeSpeechModels
import com.nullnumber1.aifit.features.summary.vm.SummaryPreviewFixtures
import com.nullnumber1.aifit.features.summary.vm.SummaryRoute
import com.nullnumber1.aifit.features.summary.vm.SummaryViewModel
import java.time.ZoneId
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val STORED_RUN = "Run"
private const val RUSSIAN_RUN = "Бег"
private const val COACH_RUN = "Лёгкий кросс у реки"
private const val RUN_NOTE = "Synthetic note about the run."
private const val RUSSIAN = "ru-w411dp-h891dp-xxhdpi"
private const val ENGLISH = "en-w411dp-h891dp-xxhdpi"

private fun runSession(title: String): WorkoutRecord {
  val run = Item("outdoor_run", null, 1, null, null, null, null, null, null, null)
  val timer = TimerSpec(null, null, null, null, null, null)
  val block = Block(BlockKind.Metcon, BlockFormat.ForTime, timer, listOf(run), null)
  return SummaryPreviewFixtures.record.copy(plan = WorkoutPlan(title, "", 60, listOf(block)))
}

/** Acceptance tests of #635 on Summary. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = RUSSIAN)
class FreeRunTitleSummaryAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val appScope = CoroutineScope(Dispatchers.Unconfined)
  private var closed = 0

  @AfterTest
  fun tearDown() {
    appScope.cancel()
  }

  @Test
  fun `Summary shows the localized title of a free run`() {
    show(summaryOf(runSession(STORED_RUN)))

    assertTitle(RUSSIAN_RUN, absent = STORED_RUN)
  }

  @Test
  fun `Summary keeps the title of a run from the coach`() {
    show(summaryOf(runSession(COACH_RUN)))

    assertTitle(COACH_RUN, absent = RUSSIAN_RUN)
  }

  @Test
  @Config(qualifiers = ENGLISH)
  fun `Summary in English shows the same title as before`() {
    show(summaryOf(runSession(STORED_RUN)))

    assertTitle(STORED_RUN, absent = RUSSIAN_RUN)
  }

  @Test
  @Config(qualifiers = ENGLISH)
  fun `a language change updates the title and keeps the entered feedback`() {
    val viewModel = summaryOf(runSession(STORED_RUN))
    var language by mutableStateOf("en")
    compose.setContent {
      InLanguage(language) { Screen { SummaryRoute(viewModel, onDone = { closed++ }) } }
    }
    compose.waitForIdle()
    enterFeedback(viewModel)
    assertTitle(STORED_RUN, absent = RUSSIAN_RUN)

    compose.runOnIdle { language = "ru" }

    assertTitle(RUSSIAN_RUN, absent = STORED_RUN)
    assertEquals(1, nodesWith(RUN_NOTE), "the entered feedback")
  }

  @Test
  fun `the restored Summary has the localized title and the entered feedback`() {
    val savedState = SavedStateHandle()
    var viewModel = summaryOf(runSession(STORED_RUN), savedState)
    val restoration = StateRestorationTester(compose)
    restoration.setContent { Screen { SummaryRoute(viewModel, onDone = { closed++ }) } }
    compose.waitForIdle()
    enterFeedback(viewModel)

    viewModel =
      summaryOf(
        runSession(STORED_RUN),
        SavedStateHandle(savedState.keys().associateWith { savedState.get<Any>(it) }),
      )
    restoration.emulateSavedInstanceStateRestore()

    assertTitle(RUSSIAN_RUN, absent = STORED_RUN)
    assertEquals(1, nodesWith(RUN_NOTE), "the entered feedback")
  }

  @Test
  fun `Summary of a deleted run closes without a title`() {
    show(summaryOf(null))
    compose.waitForIdle()

    assertEquals(1, closed, "Summary closes itself")
    assertEquals(0, nodesWith(STORED_RUN))
    assertEquals(0, nodesWith(RUSSIAN_RUN))
  }

  private fun show(viewModel: SummaryViewModel) {
    compose.setContent { Screen { SummaryRoute(viewModel, onDone = { closed++ }) } }
  }

  private fun enterFeedback(viewModel: SummaryViewModel) {
    compose.runOnIdle { viewModel.onEvent(Event.HowItWentChanged(RUN_NOTE)) }
    compose.waitForIdle()
    assertEquals(1, nodesWith(RUN_NOTE), "setup: the feedback is entered")
  }

  private fun assertTitle(title: String, absent: String) {
    compose.waitForIdle()
    assertTrue(nodesWith(title) > 0, "no title '$title'; '$absent': ${nodesWith(absent)}")
    assertEquals(0, nodesWith(absent), "views with the text '$absent'")
  }

  private fun nodesWith(text: String): Int =
    compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().size

  private fun summaryOf(
    record: WorkoutRecord?,
    savedState: SavedStateHandle = SavedStateHandle(),
  ): SummaryViewModel {
    val stored =
      object : WorkoutRepository by SummaryPreviewFixtures.workouts {
        override suspend fun get(id: String): WorkoutRecord? = record?.takeIf { it.id == id }
      }
    return SummaryViewModel(
      workoutId = SummaryPreviewFixtures.record.id,
      workouts = stored,
      journal = CoachJournalUpdater { JournalOutcome.NotDue },
      clock = Clock.System,
      zone = ZoneId.of("UTC"),
      savedStateHandle = savedState,
      appScope = appScope,
      dictation = FakeDictation(),
      speechModels = FakeSpeechModels(),
    )
  }

  @Composable
  private fun Screen(content: @Composable () -> Unit) {
    AppTheme { Surface { content() } }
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
    // The localized context is not an activity, so the owner is looked up in the original one.
    val permissions = checkNotNull(LocalActivityResultRegistryOwner.current)
    CompositionLocalProvider(
      LocalActivityResultRegistryOwner provides permissions,
      LocalContext provides localized,
      LocalResources provides localized.resources,
      LocalConfiguration provides configuration,
      content = content,
    )
  }
}
