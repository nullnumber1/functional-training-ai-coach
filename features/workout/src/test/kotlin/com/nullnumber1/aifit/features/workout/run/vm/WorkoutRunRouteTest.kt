package com.nullnumber1.aifit.features.workout.run.vm

import android.Manifest
import android.app.Application
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.speech.DictationFailure
import com.nullnumber1.aifit.core.speech.DictationState
import com.nullnumber1.aifit.core.speech.SpeechModelFailure
import com.nullnumber1.aifit.core.speech.SpeechModelState
import com.nullnumber1.aifit.core.timer.FinishReason
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.core.ui.R as CoreUiR
import com.nullnumber1.aifit.core.ui.component.SpeechModelDownloadTags
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.preview.vm.FakeDictation
import com.nullnumber1.aifit.features.workout.preview.vm.FakeSpeechModels
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.run.ui.BLOCK_CHANGE_TAP_DELAY_MS
import com.nullnumber1.aifit.features.workout.run.ui.RUN_PLAN_HEADING_TAG
import com.nullnumber1.aifit.features.workout.run.ui.RUN_REST_BUTTON_TAG
import com.nullnumber1.aifit.features.workout.run.ui.RUN_START_PAUSE_TAG
import com.nullnumber1.aifit.features.workout.run.ui.RUN_TOOLBAR_OVERFLOW_TAG
import com.nullnumber1.aifit.features.workout.run.ui.RunScreenState
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The first start asks for notifications once; the timer starts whatever the answer is. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class WorkoutRunRouteTest {

  @get:Rule val compose = createComposeRule()

  private val app: Application = ApplicationProvider.getApplicationContext()
  private val appScope = CoroutineScope(Dispatchers.Unconfined)

  @After
  fun tearDown() {
    appScope.cancel()
  }

  @Test
  fun `finishing the last for_time block opens no result sheet`() {
    val timer = FakeTimer()
    val summaries = mutableListOf<String>()
    render(
      timer,
      RecordingRegistry(answer = true),
      completedBlocks = setOf(0, 1, 2),
      onOpenSummary = { summaries += it },
    )
    timer.emit(
      RunVmFixtures.status(RunVmFixtures.FOR_TIME, TimerPhase.Work, 30.seconds, 570.seconds),
    )
    compose.waitForIdle()

    val finishLabel = app.getString(R.string.run_finish_workout)
    compose.onAllNodesWithText(app.getString(R.string.run_finish)).assertCountEquals(0)
    if (compose.onAllNodesWithText(finishLabel).fetchSemanticsNodes().isEmpty()) {
      compose.onNodeWithTag(RUN_TOOLBAR_OVERFLOW_TAG).performClick()
    }
    compose.onNodeWithText(finishLabel).performClick()
    compose.waitForIdle()

    assertEquals(listOf("finish"), timer.calls)
    compose.onAllNodesWithText(app.getString(R.string.log_metcon_result)).assertCountEquals(0)
    assertEquals(emptyList<String>(), summaries)
  }

  /** The route forwards a plan-list heading tap to the technique of that position. */
  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `tapping a plan heading opens the technique of that item`() {
    val vm = render(FakeTimer(), RecordingRegistry(answer = true), completedBlocks = setOf(0, 1))

    compose.onNodeWithTag("$RUN_PLAN_HEADING_TAG:0").performClick()
    compose.waitForIdle()

    val sheet = checkNotNull(vm.sheet.value as? RunSheet.Technique)
    assertEquals(RunVmFixtures.AMRAP, sheet.block)
    assertEquals(0, sheet.item)
  }

  /**
   * The hero's info button is the other way into the same technique sheet. A phone-sized screen and
   * a scroll to the button keep the tap on the button rather than on whatever covers it.
   */
  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `hero info button opens the technique of the shown item`() {
    val vm = render(FakeTimer(), RecordingRegistry(answer = true), catalog = techniqueCatalog)

    compose
      .onNodeWithContentDescription(
        app.getString(CoreUiR.string.technique_open, PreviewVmFixtures.exercises.first().name),
      )
      .performScrollTo()
      .assertIsDisplayed()
      .performClick()
    compose.waitUntil("the hero technique sheet opens", 5_000) {
      vm.sheet.value is RunSheet.Technique
    }

    val sheet = checkNotNull(vm.sheet.value as? RunSheet.Technique)
    assertEquals(RunVmFixtures.AMRAP, sheet.block)
    assertEquals(0, sheet.item)
  }

  @Test
  fun `a finished run renders only the finish action and no start control`() {
    render(FakeTimer(), RecordingRegistry(answer = true), completedBlocks = setOf(0, 1, 2, 3))

    compose.onNodeWithTag(RUN_START_PAUSE_TAG).assertDoesNotExist()
    compose.onNodeWithText(app.getString(R.string.run_add_round)).assertDoesNotExist()
    compose.onNodeWithText(app.getString(R.string.run_finish)).assertDoesNotExist()
    compose.onNodeWithText(app.getString(R.string.run_finish_workout)).assertIsDisplayed()
    compose.onNodeWithText(app.getString(R.string.run_in_progress)).assertDoesNotExist()
  }

  @Test
  fun `first start asks for notifications and a refusal still starts the timer`() {
    val timer = FakeTimer()
    val registry = RecordingRegistry(answer = false)
    render(timer, registry)

    tapStart()
    compose.waitForIdle()
    tapStart()
    compose.waitForIdle()
    tapStart()
    compose.waitForIdle()

    assertEquals(listOf(Manifest.permission.POST_NOTIFICATIONS), registry.requests)
    assertEquals(listOf("startBlock 2 Amrap", "pause", "resume"), timer.calls)
  }

  @Test
  fun `a granted permission is not requested again`() {
    shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    val timer = FakeTimer()
    val registry = RecordingRegistry(answer = true)
    render(timer, registry)

    tapStart()
    compose.waitForIdle()

    assertEquals(emptyList<String>(), registry.requests)
    assertEquals(listOf("startBlock 2 Amrap"), timer.calls)
  }

  @Test
  fun `first rest asks for notifications once and a later start does not ask again`() {
    val timer = FakeTimer()
    val registry = RecordingRegistry(answer = false)
    val vm = render(timer, registry, completedBlocks = setOf(0))

    compose.onNodeWithTag(RUN_REST_BUTTON_TAG).performClick()
    compose.waitForIdle()

    // The rest starts and asks at the tap; the dialog never delays the countdown.
    assertEquals(listOf("startRest 1 90"), timer.calls)
    assertEquals(listOf(Manifest.permission.POST_NOTIFICATIONS), registry.requests)

    // Move to a metcon block, then start it: the ask is shared, so Start must not ask again.
    compose.runOnIdle { vm.nextBlock() }
    compose.waitForIdle()
    compose.mainClock.advanceTimeBy(BLOCK_CHANGE_TAP_DELAY_MS + 1)
    compose.waitForIdle()

    compose.onNodeWithTag(RUN_START_PAUSE_TAG).performClick()
    compose.waitForIdle()

    assertEquals(listOf(Manifest.permission.POST_NOTIFICATIONS), registry.requests)
  }

  @Test
  fun `a granted permission is not requested when the first action is rest`() {
    shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    val timer = FakeTimer()
    val registry = RecordingRegistry(answer = true)
    render(timer, registry, completedBlocks = setOf(0))

    compose.onNodeWithTag(RUN_REST_BUTTON_TAG).performClick()
    compose.waitForIdle()

    assertEquals(emptyList<String>(), registry.requests)
    assertEquals(listOf("startRest 1 90"), timer.calls)
  }

  @Test
  fun `skipping rest ends it through the controller and brings back the Rest action`() {
    shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    val timer = FakeTimer()
    render(timer, RecordingRegistry(answer = true), completedBlocks = setOf(0))

    compose.onNodeWithTag(RUN_REST_BUTTON_TAG).performClick()
    compose.waitForIdle()
    compose.onNodeWithText(app.getString(R.string.run_skip_rest)).performClick()
    compose.waitForIdle()

    assertEquals(listOf("startRest 1 90", "skipPhase"), timer.calls)
    compose.onNodeWithTag(RUN_REST_BUTTON_TAG).assertIsDisplayed()
  }

  @Test
  fun `a finished timer leaves the adjust sheet and its draft open`() {
    val timer = FakeTimer()
    render(timer, RecordingRegistry(answer = true))

    compose.onNodeWithContentDescription(app.getString(R.string.run_adjust)).performClick()
    compose.waitForIdle()
    compose.onNodeWithText(app.getString(R.string.preview_feedback_label)).assertIsDisplayed()

    timer.emit(
      RunVmFixtures.status(
        RunVmFixtures.AMRAP,
        TimerPhase.Finished,
        finishReason = FinishReason.Completed,
      ),
    )
    compose.waitForIdle()

    compose.onNodeWithText(app.getString(R.string.preview_feedback_label)).assertIsDisplayed()
    compose.onAllNodesWithText(app.getString(R.string.log_metcon_result)).assertCountEquals(0)
  }

  @Test
  fun `a model download failure is shown on the run screen with the Adjust sheet closed`() {
    val speechModels = FakeSpeechModels()
    val vm = render(FakeTimer(), RecordingRegistry(answer = true), speechModels)

    compose.runOnIdle {
      vm.onAdjustEvent(RunAdjustEvent.Dictation.Download)
      speechModels.publish(SpeechModelState.Failed(SpeechModelFailure.Network, 167_000_000L))
    }
    compose.waitForIdle()

    compose
      .onNodeWithText(app.getString(R.string.preview_model_download_failed))
      .assertIsDisplayed()
    compose.onAllNodesWithText(app.getString(R.string.preview_feedback_label)).assertCountEquals(0)
  }

  @Test
  fun `retry from the run screen opens Adjust and retries the download`() {
    val speechModels = FakeSpeechModels()
    val vm = render(FakeTimer(), RecordingRegistry(answer = true), speechModels)
    compose.runOnIdle {
      vm.onAdjustEvent(RunAdjustEvent.Dictation.Download)
      speechModels.publish(SpeechModelState.Failed(SpeechModelFailure.Network, 167_000_000L))
    }
    compose.waitForIdle()

    val downloadsBeforeRetry = speechModels.downloads
    compose.onNodeWithText(app.getString(R.string.preview_retry)).performClick()
    compose.waitForIdle()

    compose.onNodeWithText(app.getString(R.string.preview_feedback_label)).assertIsDisplayed()
    assertEquals(downloadsBeforeRetry + 1, speechModels.downloads)
  }

  @Test
  fun `a dictation message is hosted by the Adjust sheet while it is open`() {
    val vm = render(FakeTimer(), RecordingRegistry(answer = true))

    compose.onNodeWithContentDescription(app.getString(R.string.run_adjust)).performClick()
    compose.waitForIdle()
    compose.runOnIdle { vm.onAdjustEvent(RunAdjustEvent.Dictation.PermissionDenied) }
    compose.waitForIdle()

    // A modal sheet is a separate window, so assert presence rather than intersection with the
    // Activity root (the sheet's own screenshot test uses the same check).
    compose.onNodeWithText(app.getString(R.string.preview_no_microphone)).assertExists()
  }

  @Test
  fun `a message arriving in another sheet with Adjust closed is hosted above the scrim`() {
    val timer = FakeTimer()
    val speechModels = FakeSpeechModels()
    val vm = render(timer, RecordingRegistry(answer = true), speechModels)

    compose.onNodeWithContentDescription(app.getString(R.string.run_adjust)).performClick()
    compose.waitForIdle()
    compose.runOnIdle { vm.onAdjustEvent(RunAdjustEvent.Dismiss) }
    compose.waitForIdle()
    openTechniqueSheet(vm)

    failDownload(vm, speechModels)
    val downloadsBeforeRetry = speechModels.downloads

    val message = app.getString(R.string.preview_model_download_failed)
    compose.onAllNodesWithText(message).assertCountEquals(1)
    // The snackbar must belong to the sheet window, not the scrimmed Activity window.
    assertNotEquals(
      rootWithDescription(app.getString(R.string.run_start))?.id,
      rootWithText(message)?.id,
    )
    compose.onNodeWithText(app.getString(R.string.preview_retry)).performClick()
    compose.waitForIdle()

    assertEquals(downloadsBeforeRetry + 1, speechModels.downloads)
    compose.onNodeWithText(app.getString(R.string.preview_feedback_label)).assertIsDisplayed()
  }

  @Test
  fun `a message arriving above an open Adjust sheet is hosted by the top sheet`() {
    val timer = FakeTimer()
    val speechModels = FakeSpeechModels()
    val vm = render(timer, RecordingRegistry(answer = true), speechModels)

    compose.onNodeWithContentDescription(app.getString(R.string.run_adjust)).performClick()
    compose.waitForIdle()
    openTechniqueSheet(vm)
    failDownload(vm, speechModels)
    val downloadsBeforeRetry = speechModels.downloads

    val message = app.getString(R.string.preview_model_download_failed)
    compose.onAllNodesWithText(message).assertCountEquals(1)
    assertNotEquals(
      rootWithDescription(app.getString(R.string.run_start))?.id,
      rootWithText(message)?.id,
    )
    compose.onNodeWithText(app.getString(R.string.preview_retry)).performClick()
    compose.waitForIdle()

    assertEquals(downloadsBeforeRetry + 1, speechModels.downloads)
    compose.onNodeWithText(app.getString(R.string.preview_feedback_label)).assertIsDisplayed()
  }

  @Test
  fun `download button starts the model download from Adjust`() {
    val dictation = FakeDictation()
    val models = FakeSpeechModels()
    val vm = render(FakeTimer(), RecordingRegistry(answer = true), models, dictation)
    showModelDownloadDialog(vm, dictation)

    compose.onNodeWithTag(SpeechModelDownloadTags.DIALOG).assertIsDisplayed()
    compose.onNodeWithTag(SpeechModelDownloadTags.CONFIRM).performClick()
    compose.waitForIdle()

    compose.runOnIdle { assertEquals(1, models.downloads) }
    compose.onNodeWithTag(SpeechModelDownloadTags.DIALOG).assertIsNotDisplayed()
  }

  @Test
  fun `cancel only dismisses the dialog without downloading`() {
    val dictation = FakeDictation()
    val models = FakeSpeechModels()
    val vm = render(FakeTimer(), RecordingRegistry(answer = true), models, dictation)
    showModelDownloadDialog(vm, dictation)

    compose.onNodeWithTag(SpeechModelDownloadTags.DIALOG).assertIsDisplayed()
    compose.onNodeWithTag(SpeechModelDownloadTags.DISMISS).performClick()
    compose.waitForIdle()

    compose.runOnIdle { assertEquals(0, models.downloads) }
    compose.onNodeWithTag(SpeechModelDownloadTags.DIALOG).assertIsNotDisplayed()
  }

  private fun showModelDownloadDialog(vm: WorkoutRunViewModel, dictation: FakeDictation) {
    compose.runOnIdle {
      vm.onAdjustEvent(RunAdjustEvent.Open)
      vm.onAdjustEvent(RunAdjustEvent.Dictation.Toggle)
      dictation.publish(DictationState.Failed(DictationFailure.ModelMissing))
    }
    compose.waitForIdle()
  }

  /** Dialogs are separate semantics roots, so their snackbar is not in the run screen's window. */
  private fun rootWithText(text: String): SemanticsNode? = rootWith { node ->
    node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text }
  }

  private fun rootWithDescription(description: String): SemanticsNode? = rootWith { node ->
    node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any {
      it == description
    }
  }

  private fun rootWith(matches: (SemanticsNode) -> Boolean): SemanticsNode? {
    fun SemanticsNode.contains(): Boolean = matches(this) || children.any { it.contains() }
    val root = compose.onAllNodes(isRoot()).fetchSemanticsNodes().firstOrNull { it.contains() }
    assertNotNull(root)
    return root
  }

  private fun openTechniqueSheet(vm: WorkoutRunViewModel) {
    compose.runOnIdle {
      val run = (vm.state.value as RunScreenState.Ready).run
      vm.onAdjustEvent(RunAdjustEvent.OpenTechniqueItem(run.blockIndex, run.itemIndex ?: 0))
    }
    compose.waitForIdle()
    compose.onNodeWithText(app.getString(CoreUiR.string.technique_empty)).assertIsDisplayed()
  }

  private fun failDownload(vm: WorkoutRunViewModel, speechModels: FakeSpeechModels) {
    compose.runOnIdle {
      vm.onAdjustEvent(RunAdjustEvent.Dictation.Download)
      speechModels.publish(SpeechModelState.Failed(SpeechModelFailure.Network, 167_000_000L))
    }
    compose.waitForIdle()
  }

  private fun tapStart() {
    // Each tap is a separate one: a quick second tap on the same button is ignored.
    compose.mainClock.advanceTimeBy(BLOCK_CHANGE_TAP_DELAY_MS + 1)
    compose.onNodeWithContentDescription(app.getString(startLabel())).performClick()
  }

  /** The start control is labelled by what it does next: start, pause or resume. */
  private fun startLabel(): Int =
    listOf(R.string.run_pause, R.string.run_resume).firstOrNull { label ->
      compose
        .onAllNodes(hasContentDescription(app.getString(label)))
        .fetchSemanticsNodes()
        .isNotEmpty()
    } ?: R.string.run_start

  private fun render(
    timer: FakeTimer,
    registry: RecordingRegistry,
    speechModels: FakeSpeechModels? = null,
    dictation: FakeDictation? = null,
    completedBlocks: Set<Int> = setOf(0, 1),
    onOpenSummary: (String) -> Unit = {},
    catalog: CatalogRepository = PreviewVmFixtures.catalog,
  ): WorkoutRunViewModel {
    val workouts = FakeRunWorkouts(RunVmFixtures.record(completedBlocks = completedBlocks))
    val vm =
      WorkoutRunViewModel(
        RunVmFixtures.ID,
        workouts,
        catalog,
        timer,
        SavedStateHandle(),
        app::getString,
        dictation = dictation,
        speechModels = speechModels,
        appScope = appScope,
      )
    val owner =
      object : ActivityResultRegistryOwner {
        override val activityResultRegistry: ActivityResultRegistry = registry
      }
    compose.setContent {
      CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
        AppTheme { Surface { WorkoutRunRoute(vm, onOpenSummary = onOpenSummary, onBack = {}) } }
      }
    }
    compose.waitForIdle()
    return vm
  }
}

/**
 * The shared catalog with an image on the hero exercise, so the hero shows its technique button.
 */
private val techniqueCatalog: CatalogRepository =
  object : CatalogRepository by PreviewVmFixtures.catalog {
    private val hero = PreviewVmFixtures.exercises.first().id

    override fun observeAll(): Flow<List<Exercise>> =
      flowOf(
        PreviewVmFixtures.exercises.map { exercise ->
          if (exercise.id == hero) exercise.copy(images = listOf("missing.png")) else exercise
        },
      )
  }

/** Answers every permission request at once and remembers what was asked. */
private class RecordingRegistry(private val answer: Boolean) : ActivityResultRegistry() {
  val requests = mutableListOf<String>()

  override fun <I, O> onLaunch(
    requestCode: Int,
    contract: ActivityResultContract<I, O>,
    input: I,
    options: ActivityOptionsCompat?,
  ) {
    requests += input as String
    dispatchResult(requestCode, answer)
  }
}
