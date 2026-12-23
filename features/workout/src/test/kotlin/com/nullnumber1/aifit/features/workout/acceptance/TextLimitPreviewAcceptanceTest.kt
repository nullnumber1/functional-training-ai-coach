package com.nullnumber1.aifit.features.workout.acceptance

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasSetTextAction
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.features.workout.preview.vm.FakeDictation
import com.nullnumber1.aifit.features.workout.preview.vm.FakeSpeechModels
import com.nullnumber1.aifit.features.workout.preview.vm.KEY_FEEDBACK
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.preview.vm.WorkoutPreviewRoute
import com.nullnumber1.aifit.features.workout.preview.vm.WorkoutPreviewViewModel
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Acceptance tests of #702: "What should change?" in the workout preview. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class TextLimitPreviewAcceptanceTest : RestoredTextLimitRules() {
  private val appScope = CoroutineScope(Dispatchers.Unconfined)
  private var savedState = SavedStateHandle()
  private var viewModel: WorkoutPreviewViewModel? = null

  /** The rework and the saved state use the same text. */
  override val kept: String
    get() {
      val text = checkNotNull(viewModel).feedbackField.text.toString()
      assertEquals(text, savedState.get<String>(KEY_FEEDBACK), "the saved text")
      return text
    }

  @After
  fun tearDown() {
    appScope.cancel()
  }

  override fun prepare(text: String) = restore(text)

  override fun restore(text: String) {
    savedState = SavedStateHandle(mapOf(KEY_FEEDBACK to text))
    restart()
  }

  override fun restart() {
    viewModel =
      WorkoutPreviewViewModel(
        workoutId = PreviewVmFixtures.record.id,
        workouts = PreviewVmFixtures.workouts,
        catalog = PreviewVmFixtures.catalog,
        reworker = PreviewVmFixtures.reworker,
        confirmer = PreviewVmFixtures.confirmer,
        clock = Clock.System,
        zone = ZoneId.of("UTC"),
        appScope = appScope,
        dictation = FakeDictation(),
        speechModels = FakeSpeechModels(),
        savedState = savedState,
      )
  }

  @Composable
  override fun Screen() {
    WorkoutPreviewRoute(checkNotNull(viewModel), onBack = {}, onOpenRun = {})
  }

  /** The bar is pinned; the copy that is only measured has no semantics. */
  override fun field(): SemanticsNodeInteraction = compose.onNode(hasSetTextAction())
}
