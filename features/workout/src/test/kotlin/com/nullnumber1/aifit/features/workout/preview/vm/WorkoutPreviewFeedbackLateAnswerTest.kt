package com.nullnumber1.aifit.features.workout.preview.vm

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ai.usecase.ReworkOutcome
import com.nullnumber1.aifit.core.ai.usecase.WorkoutReworker
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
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

/**
 * What the owner sees and sends while the workout and the catalog answer late (#688). The checks
 * read the screen only, so they do not depend on how the view model keeps the text.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WorkoutPreviewFeedbackLateAnswerTest {

  @get:Rule val compose = createComposeRule()

  private val appScope = CoroutineScope(Dispatchers.Unconfined)
  private val answers = LateAnswers()
  private val savedState = SavedStateHandle()
  private val sent = mutableListOf<String>()

  @After
  fun tearDown() {
    appScope.cancel()
  }

  @Test
  fun `letters keep their order while the workout and the catalog answer late`() {
    val vm = opened()

    PHRASE.forEachIndexed { index, letter ->
      typeBeforeAnswer(letter, version = index + 1)

      val shown = field().fetchSemanticsNode().config
      val step = "after letter ${index + 1}"
      assertEquals(PHRASE.take(index + 1), shown[SemanticsProperties.EditableText].text, step)
      assertEquals(TextRange(index + 1), shown[SemanticsProperties.TextSelectionRange], step)
    }
    val content = vm.state.value as PreviewUiState.Content
    assertEquals(answers.title(PHRASE.length), content.title)
    assertEquals(PHRASE, savedState.get<String>(KEY_FEEDBACK))
  }

  @Test
  fun `rework tapped after the last letter sends the typed text`() {
    opened()
    PHRASE.forEachIndexed { index, letter -> typeBeforeAnswer(letter, version = index + 1) }

    val rework =
      ApplicationProvider.getApplicationContext<Context>().getString(R.string.preview_rework)
    compose.onNodeWithText(rework).performClick()
    compose.waitForIdle()

    assertEquals(listOf(PHRASE), sent)
  }

  /** The answer belongs to an older read; it rebuilds the whole state after the letter is typed. */
  private fun typeBeforeAnswer(letter: Char, version: Int) {
    field().performTextInput(letter.toString())
    compose.runOnUiThread { answers.send(version) }
    compose.waitForIdle()
  }

  private fun opened(): WorkoutPreviewViewModel {
    answers.send(version = 0)
    val vm =
      WorkoutPreviewViewModel(
        workoutId = PreviewVmFixtures.record.id,
        workouts = answers.workouts,
        catalog = answers.catalog,
        reworker =
          WorkoutReworker { _, text ->
            sent += text
            ReworkOutcome.Reworked
          },
        confirmer = PreviewVmFixtures.confirmer,
        clock = Clock.System,
        zone = ZoneId.of("UTC"),
        appScope = appScope,
        dictation = FakeDictation(),
        speechModels = FakeSpeechModels(),
        savedState = savedState,
      )
    compose.setContent {
      AppTheme { Surface { WorkoutPreviewRoute(vm, onBack = {}, onOpenRun = {}) } }
    }
    compose.waitForIdle()
    return vm
  }

  /** The copy that is only measured has no semantics, so the placed field is the only match. */
  private fun field(): SemanticsNodeInteraction = compose.onNode(hasSetTextAction())

  private companion object {
    const val PHRASE = "less volume"
  }
}

/** A workout and a catalog that answer only when the test sends the next version. */
internal class LateAnswers {
  private val records = MutableSharedFlow<WorkoutRecord?>(replay = 1)
  private val exercises = MutableSharedFlow<List<Exercise>>(replay = 1)

  val workouts: WorkoutRepository =
    object : WorkoutRepository by PreviewVmFixtures.workouts {
      override fun observe(id: String): Flow<WorkoutRecord?> = records
    }

  val catalog: CatalogRepository =
    object : CatalogRepository by PreviewVmFixtures.catalog {
      override fun observeAll(): Flow<List<Exercise>> = exercises
    }

  /** A new plan title and new exercise names, so every answer changes the state. */
  fun send(version: Int) {
    val record = PreviewVmFixtures.record
    records.tryEmit(record.copy(plan = record.plan.copy(title = title(version))))
    exercises.tryEmit(PreviewVmFixtures.exercises.map { it.copy(name = "${it.name} $version") })
  }

  fun title(version: Int) = "Session $version"
}
