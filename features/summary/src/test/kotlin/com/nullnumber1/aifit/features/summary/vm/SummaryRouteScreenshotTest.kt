package com.nullnumber1.aifit.features.summary.vm

import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.speech.DictationFailure
import com.nullnumber1.aifit.core.speech.DictationState
import com.nullnumber1.aifit.core.ui.testing.assertAllTextFromResources
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.summary.SummaryReducer.Event
import java.time.ZoneId
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SummaryRouteScreenshotTest {

  @get:Rule val compose = createComposeRule()

  private val appScope = CoroutineScope(Job())

  @After
  fun tearDown() {
    appScope.cancel()
  }

  @Test
  fun modelDownloadDialog() =
    capture(ThemeMode.Light, SummaryPreviewFixtures.workouts, "summary_route_model_dialog") {
      viewModel,
      dictation,
      _ ->
      // Only a failure of our own dictation opens the dialog; claim the microphone first.
      viewModel.onDictate()
      dictation.publish(DictationState.Failed(DictationFailure.ModelMissing))
    }

  @Test
  @Config(sdk = [35], qualifiers = "en-rXA-w411dp-h891dp-xxhdpi")
  fun `all visible texts come from resources`() {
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
      )
    compose.setContent { AppTheme { Surface { SummaryRoute(viewModel, onDone = {}) } } }
    compose.waitForIdle()

    assertAllTextFromResources(
      compose,
      allow = { text ->
        // Synthetic plan title and block count from SummaryPreviewFixtures.
        text == SummaryPreviewFixtures.record.plan.title ||
          text == SummaryPreviewFixtures.record.plan.blocks.size.toString()
      },
    )
  }

  @Test fun route() = capture(ThemeMode.Light, SummaryPreviewFixtures.workouts, "summary_route")

  @Test
  fun routeDark() = capture(ThemeMode.Dark, SummaryPreviewFixtures.workouts, "summary_route_dark")

  @Test
  fun saveError() =
    capture(ThemeMode.Light, SummaryPreviewFixtures.failingWorkouts, "summary_route_error") {
      vm,
      _,
      _ ->
      vm.onEvent(Event.EffortChanged(7))
      vm.onEvent(Event.Save)
    }

  @Test
  fun saveErrorDark() =
    capture(ThemeMode.Dark, SummaryPreviewFixtures.failingWorkouts, "summary_route_error_dark") {
      vm,
      _,
      _ ->
      vm.onEvent(Event.EffortChanged(7))
      vm.onEvent(Event.Save)
    }

  @Test
  fun loadFailed() =
    capture(
      ThemeMode.Light,
      SummaryPreviewFixtures.unreadableWorkouts,
      "summary_route_load_failed",
    )

  @Test
  fun loadFailedDark() =
    capture(
      ThemeMode.Dark,
      SummaryPreviewFixtures.unreadableWorkouts,
      "summary_route_load_failed_dark",
    )

  private fun capture(
    mode: ThemeMode,
    workouts: WorkoutRepository,
    name: String,
    act: (SummaryViewModel, FakeDictation, FakeSpeechModels) -> Unit = { _, _, _ -> },
  ) {
    val dictation = FakeDictation()
    val speechModels = FakeSpeechModels()
    val viewModel =
      SummaryViewModel(
        workoutId = SummaryPreviewFixtures.record.id,
        workouts = workouts,
        journal = SummaryPreviewFixtures.journal,
        clock = Clock.System,
        zone = ZoneId.of("UTC"),
        savedStateHandle = SavedStateHandle(),
        appScope = appScope,
        dictation = dictation,
        speechModels = speechModels,
      )
    val theme = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent {
      AppTheme(theme.value) { Surface { SummaryRoute(viewModel, onDone = {}) } }
    }
    compose.waitForIdle()
    compose.runOnIdle { act(viewModel, dictation, speechModels) }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }
}
