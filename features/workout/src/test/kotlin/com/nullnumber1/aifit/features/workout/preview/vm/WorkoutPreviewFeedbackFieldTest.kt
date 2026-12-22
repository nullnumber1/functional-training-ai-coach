package com.nullnumber1.aifit.features.workout.preview.vm

import android.content.Context
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Surface
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.ai.usecase.ReworkOutcome
import com.nullnumber1.aifit.core.ai.usecase.WorkoutReworker
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.FREE_TEXT_MAX_LENGTH
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.speech.DictationState
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.preview.PreviewUiState
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** One text for the feedback field, the rework, the dictation and the saved state (#688). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WorkoutPreviewFeedbackFieldTest {

  @get:Rule val compose = createComposeRule()

  private val appScope = CoroutineScope(Dispatchers.Unconfined)
  private val records = MutableSharedFlow<WorkoutRecord?>(replay = 1)
  private val exercises = MutableSharedFlow<List<Exercise>>(replay = 1)
  private val dictation = FakeDictation()
  private val savedState = SavedStateHandle()
  private val sent = mutableListOf<String>()
  private var outcome: ReworkOutcome = ReworkOutcome.Reworked

  @After
  fun tearDown() {
    appScope.cancel()
  }

  @Test
  fun `letters keep their order while the workout and the catalog answer late`() {
    val vm = opened()

    PHRASE.forEachIndexed { index, letter ->
      field().performTextInput(letter.toString())
      // Answers to older reads: each one rebuilds the whole state after the letter is typed.
      compose.runOnUiThread { answer(version = index + 1) }
      compose.waitForIdle()

      vm.feedbackField.assertShows(PHRASE.take(index + 1))
    }
    assertEquals(title(PHRASE.length), (vm.state.value as PreviewUiState.Content).title)
    assertEquals(PHRASE, savedState.get<String>(KEY_FEEDBACK))
  }

  @Test
  fun `restored text waits for a late first answer and typing goes on at its end`() {
    savedState[KEY_FEEDBACK] = "less vol"
    val vm = viewModel()
    show(vm)
    compose.onNode(hasSetTextAction()).assertDoesNotExist()

    compose.runOnUiThread { answer(version = 0) }
    compose.waitForIdle()
    field().performTextInput("ume")
    compose.waitForIdle()

    vm.feedbackField.assertShows(PHRASE)
    assertEquals(PHRASE, savedState.get<String>(KEY_FEEDBACK))
  }

  @Test
  fun `an insertion and a deletion in the middle keep their place`() {
    val vm = opened()
    field().performTextInput("less lume")

    field().performTextInputSelection(TextRange(5))
    field().performTextInput("v")
    field().performTextInput("o")
    compose.waitForIdle()
    vm.feedbackField.assertShows(PHRASE, cursor = 7)

    field().performTextInputSelection(TextRange(0, 5))
    field().performTextInput("")
    compose.waitForIdle()
    vm.feedbackField.assertShows("volume", cursor = 0)
  }

  @Test
  fun `rework sends the text of the field even before the state follows it`() {
    val vm = opened()

    compose.runOnUiThread {
      vm.feedbackField.edit { append(PHRASE) }
      vm.rework()
    }
    compose.waitForIdle()

    assertEquals(listOf(PHRASE), sent)
    vm.feedbackField.assertShows("")
    assertEquals("", savedState.get<String>(KEY_FEEDBACK))
  }

  @Test
  fun `a failed rework keeps the text and the edited text is sent again`() {
    outcome = ReworkOutcome.Failed(AiFailureKind.Server, emptyList())
    val vm = opened()
    field().performTextInput("less")

    tapRework()
    vm.feedbackField.assertShows("less")

    field().performTextInput(" volume")
    outcome = ReworkOutcome.Reworked
    tapRework()

    assertEquals(listOf("less", PHRASE), sent)
    vm.feedbackField.assertShows("")
  }

  @Test
  fun `dictated text is added to the typed text`() {
    val vm = opened()
    field().performTextInput("less")

    compose.runOnIdle { vm.onSheetEvent(PreviewSheetEvent.Dictation.Toggle) }
    compose.runOnIdle { dictation.publish(DictationState.Recognized("volume")) }
    compose.waitForIdle()

    vm.feedbackField.assertShows(PHRASE)
  }

  @Test
  fun `typed text stops at the free text limit`() {
    val vm = opened()
    val almostFull = "x".repeat(FREE_TEXT_MAX_LENGTH - 1)
    field().performTextInput(almostFull)

    field().performTextInput("yz")
    compose.waitForIdle()

    vm.feedbackField.assertShows(almostFull + "y")
    assertEquals(FREE_TEXT_MAX_LENGTH, savedState.get<String>(KEY_FEEDBACK)?.length)
  }

  private fun opened(): WorkoutPreviewViewModel {
    answer(version = 0)
    return viewModel().also(::show)
  }

  private fun show(vm: WorkoutPreviewViewModel) {
    compose.setContent {
      AppTheme { Surface { WorkoutPreviewRoute(vm, onBack = {}, onOpenRun = {}) } }
    }
    compose.waitForIdle()
  }

  /** A new plan title and new exercise names, so every answer changes the state. */
  private fun answer(version: Int) {
    val record = PreviewVmFixtures.record
    records.tryEmit(record.copy(plan = record.plan.copy(title = title(version))))
    exercises.tryEmit(PreviewVmFixtures.exercises.map { it.copy(name = "${it.name} $version") })
  }

  private fun title(version: Int) = "Session $version"

  private fun viewModel() =
    WorkoutPreviewViewModel(
      workoutId = PreviewVmFixtures.record.id,
      workouts = LateWorkouts(records),
      catalog = LateCatalog(exercises),
      reworker =
        WorkoutReworker { _, text ->
          sent += text
          outcome
        },
      confirmer = PreviewVmFixtures.confirmer,
      clock = Clock.System,
      zone = ZoneId.of("UTC"),
      appScope = appScope,
      dictation = dictation,
      speechModels = FakeSpeechModels(),
      savedState = savedState,
    )

  private fun tapRework() {
    val label =
      ApplicationProvider.getApplicationContext<Context>().getString(R.string.preview_rework)
    compose.onNodeWithText(label).performClick()
    compose.waitForIdle()
  }

  /** The copy that is only measured has no semantics, so the placed field is the only match. */
  private fun field(): SemanticsNodeInteraction = compose.onNode(hasSetTextAction())

  private fun TextFieldState.assertShows(expected: String, cursor: Int = expected.length) {
    assertEquals(expected, text.toString())
    assertEquals(TextRange(cursor), selection)
  }

  private class LateWorkouts(private val answers: Flow<WorkoutRecord?>) :
    WorkoutRepository by PreviewVmFixtures.workouts {
    override fun observe(id: String): Flow<WorkoutRecord?> = answers
  }

  private class LateCatalog(private val answers: Flow<List<Exercise>>) :
    CatalogRepository by PreviewVmFixtures.catalog {
    override fun observeAll(): Flow<List<Exercise>> = answers
  }

  private companion object {
    const val PHRASE = "less volume"
  }
}
