package com.nullnumber1.aifit.features.workout.acceptance

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.acceptance.PickerExercise.BackSquat
import com.nullnumber1.aifit.features.workout.acceptance.PickerExercise.OwnerDrill
import com.nullnumber1.aifit.features.workout.acceptance.PickerExercise.PullUp
import com.nullnumber1.aifit.features.workout.acceptance.PickerExercise.TreadmillRun
import com.nullnumber1.aifit.features.workout.acceptance.PickerExercise.ZercherLunge
import com.nullnumber1.aifit.features.workout.preview.vm.FakeDictation
import com.nullnumber1.aifit.features.workout.preview.vm.FakeSpeechModels
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewSheet
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewSheetEvent
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.preview.vm.WorkoutPreviewRoute
import com.nullnumber1.aifit.features.workout.preview.vm.WorkoutPreviewViewModel
import com.nullnumber1.aifit.features.workout.run.vm.EditableRunWorkouts
import com.nullnumber1.aifit.features.workout.run.vm.FakeRunWorkouts
import com.nullnumber1.aifit.features.workout.run.vm.FakeTimer
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustEvent
import com.nullnumber1.aifit.features.workout.run.vm.RunSheet
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures
import com.nullnumber1.aifit.features.workout.run.vm.WorkoutRunRoute
import com.nullnumber1.aifit.features.workout.run.vm.WorkoutRunViewModel
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val STRENGTH_BLOCK = 1
private const val ITEM_NAME_TAG = "item_exercise_name"

/** The exercises that no block of the plan shows, so their names belong to the picker alone. */
private val offered = listOf(OwnerDrill, PullUp, TreadmillRun, ZercherLunge)

/** Acceptance tests of #625 on the picker and the item editor of the preview and of the run. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class PickerNamesAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val context: Context = ApplicationProvider.getApplicationContext()
  private val appScope = CoroutineScope(Dispatchers.Unconfined)
  private val catalog = PickerCatalog(TextLanguage.RU)

  @AfterTest
  fun tearDown() {
    appScope.cancel()
  }

  @Test
  fun `the picker of the preview lists Russian names in their own order`() {
    val screen = openPreview()
    screen.openPicker()

    assertRussianOrder()
  }

  @Test
  fun `the picker of the run lists Russian names in their own order`() {
    val screen = openRun()
    screen.openPicker()

    assertRussianOrder()
  }

  @Test
  fun `the picker of the preview finds an exercise by both names`() {
    val screen = openPreview()
    screen.openPicker()

    assertFindsByBothNames(screen)
  }

  @Test
  fun `the picker of the run finds an exercise by both names`() {
    val screen = openRun()
    screen.openPicker()

    assertFindsByBothNames(screen)
  }

  @Test
  fun `the item editor of the preview has a Russian title before and after a choice`() {
    assertEditorTitles(openPreview())
  }

  @Test
  fun `the item editor of the run has a Russian title before and after a choice`() {
    assertEditorTitles(openRun())
  }

  @Test
  fun `an exercise without a translation keeps its name in the picker`() {
    val screen = openPreview()
    screen.openPicker()
    screen.search("owner")

    assertEquals(listOf(OwnerDrill.english), shownNames())
  }

  @Test
  fun `the item editor names an old merged exercise like the kept one`() {
    val plan = PreviewVmFixtures.record.plan.withExercise(STRENGTH_BLOCK, MERGED_TREADMILL_ID)
    val screen = openPreview(plan)
    screen.openEditor()

    assertEquals(TreadmillRun.russian, editorTitle())
  }

  @Test
  fun `a choice by the Russian name stores the id of the exercise`() {
    val screen = openPreview()
    screen.openPicker()
    screen.search("подтяг")
    pick(PullUp.russian)

    assertEquals(1, screen.edits.size)
    assertEquals(PullUp.id, screen.edits[0].blocks[STRENGTH_BLOCK].items.last().exerciseId)
    assertTrue(PullUp.russian.orEmpty() !in screen.edits[0].toString(), "a name in the plan")
  }

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `in English the names, the order and the search stay as before`() {
    catalog.appLanguage.value = TextLanguage.EN
    val screen = openPreview()
    screen.openPicker()
    assertEquals(offered.map { it.english }, shownNames())

    screen.search("run")
    assertEquals(listOf(TreadmillRun.english), shownNames())

    screen.search("подтяг")
    assertEquals(emptyList(), shownNames())
  }

  @Test
  fun `Back from a technique returns to the Russian query and its result`() {
    val screen = openPreview()
    screen.openPicker()
    screen.search("подтяг")
    assertEquals(listOf(PullUp.russian), shownNames())

    val picker = assertIs<PreviewSheet.ExercisePicker>(screen.viewModel.sheet.value)
    val option = picker.options.first { it.id == PullUp.id }
    screen.event(PreviewSheetEvent.OpenTechniqueFromOption(option))
    assertIs<PreviewSheet.Technique>(screen.viewModel.sheet.value)
    screen.event(PreviewSheetEvent.Dismiss)

    assertEquals(listOf(PullUp.russian), shownNames())
    assertEquals(1, compose.onAllNodesWithText("подтяг").fetchSemanticsNodes().size, "query")
  }

  @Test
  fun `the picker restored after process death has Russian names`() {
    val screen = openPreview()
    screen.openPicker()

    screen.recreate()

    assertIs<PreviewSheet.ExercisePicker>(screen.viewModel.sheet.value)
    assertRussianOrder()
  }

  @Test
  fun `the item editor restored after process death has a Russian title`() {
    val screen = openPreview()
    screen.openEditor()

    screen.recreate()

    assertIs<PreviewSheet.ItemEdit>(screen.viewModel.sheet.value)
    assertEquals(BackSquat.russian, editorTitle())
  }

  @Test
  fun `two taps on one row of the preview add one exercise`() {
    val screen = openPreview()
    screen.openPicker()
    val picker = assertIs<PreviewSheet.ExercisePicker>(screen.viewModel.sheet.value)
    val option = picker.options.first { it.id == PullUp.id }

    compose.runOnIdle {
      repeat(2) { screen.viewModel.onSheetEvent(PreviewSheetEvent.PickExercise(option)) }
    }
    compose.waitForIdle()

    assertEquals(1, screen.edits.size)
  }

  @Test
  fun `two taps on one row of the run add one exercise`() {
    val screen = openRun()
    screen.openPicker()
    val picker = assertIs<RunSheet.ExercisePicker>(screen.viewModel.sheet.value)
    val option = picker.options.first { it.id == PullUp.id }

    compose.runOnIdle {
      repeat(2) { screen.viewModel.onAdjustEvent(RunAdjustEvent.PickExercise(option)) }
    }
    compose.waitForIdle()

    assertEquals(1, screen.edits.size)
  }

  @Test
  fun `an exercise that left the catalog keeps its fallback and is not offered`() {
    val plan = PreviewVmFixtures.record.plan.withExercise(STRENGTH_BLOCK, UNKNOWN_EXERCISE_ID)
    val screen = openPreview(plan)
    screen.openEditor()
    assertEquals(UNKNOWN_EXERCISE_ID, editorTitle())

    screen.event(PreviewSheetEvent.OpenPickerFromItem)

    val picker = assertIs<PreviewSheet.ExercisePicker>(screen.viewModel.sheet.value)
    assertEquals(PickerExercise.entries.map { it.id }.toSet(), picker.options.map { it.id }.toSet())
  }

  @Test
  fun `the next opening of the picker follows a language change`() {
    catalog.appLanguage.value = TextLanguage.EN
    val screen = openPreview()
    screen.openPicker()
    assertEquals(offered.map { it.english }, shownNames())

    compose.runOnIdle { catalog.appLanguage.value = TextLanguage.RU }
    screen.event(PreviewSheetEvent.Dismiss)
    screen.openPicker()

    assertRussianOrder()
  }

  private fun assertRussianOrder() {
    // An untranslated name has no agreed place among the Russian ones.
    assertEquals(
      listOf(TreadmillRun.russian, ZercherLunge.russian, PullUp.russian),
      shownNames().filter { it != OwnerDrill.english },
    )
  }

  private fun assertFindsByBothNames(screen: PickerScreen) {
    screen.search("ПОДТЯГ")
    assertEquals(listOf(PullUp.russian), shownNames(), "Russian query")

    screen.search("pull")
    assertEquals(listOf(PullUp.russian), shownNames(), "English query")
  }

  private fun assertEditorTitles(screen: PickerScreen) {
    screen.openEditor()
    assertEquals(BackSquat.russian, editorTitle())

    screen.openPickerFromEditor()
    screen.search("pull")
    pick(PullUp.russian)

    assertEquals(PullUp.russian, editorTitle())
  }

  /** Both names of every exercise the plan does not have, as shown from top to bottom. */
  private fun shownNames(): List<String> {
    compose.waitForIdle()
    return offered
      .flatMap { listOfNotNull(it.english, it.russian).distinct() }
      .flatMap { name ->
        compose.onAllNodesWithText(name, useUnmergedTree = true).fetchSemanticsNodes().map {
          name to it.positionInRoot.y
        }
      }
      .sortedBy { it.second }
      .map { it.first }
  }

  private fun pick(name: String?) {
    compose.onNodeWithText(name.orEmpty()).performClick()
    compose.waitForIdle()
  }

  private fun editorTitle(): String? {
    compose.waitForIdle()
    return compose
      .onNodeWithTag(ITEM_NAME_TAG, useUnmergedTree = true)
      .fetchSemanticsNode()
      .config
      .getOrNull(SemanticsProperties.Text)
      ?.joinToString("") { it.text }
  }

  private fun openPreview(plan: WorkoutPlan = PreviewVmFixtures.record.plan): PreviewPicker {
    val screen = PreviewPicker(plan)
    compose.setContent {
      AppTheme {
        Surface {
          key(screen.viewModel) {
            WorkoutPreviewRoute(screen.viewModel, onBack = {}, onOpenRun = {})
          }
        }
      }
    }
    compose.waitForIdle()
    return screen
  }

  private fun openRun(): RunPicker {
    val screen = RunPicker()
    compose.setContent {
      AppTheme { Surface { WorkoutRunRoute(screen.viewModel, onOpenSummary = {}, onBack = {}) } }
    }
    compose.waitForIdle()
    return screen
  }

  /** The same steps on both screens that open the picker. */
  private interface PickerScreen {
    fun openPicker()

    fun openEditor()

    fun openPickerFromEditor()

    fun search(query: String)
  }

  private inner class PreviewPicker(plan: WorkoutPlan) : PickerScreen {
    private val workouts =
      EditableRunWorkouts(FakeRunWorkouts(PreviewVmFixtures.record.copy(plan = plan)))
    private var savedState = SavedStateHandle()
    var viewModel by mutableStateOf(create())
      private set

    val edits: List<WorkoutPlan>
      get() = workouts.edits.map { it.after }

    override fun openPicker() = event(PreviewSheetEvent.OpenPicker(STRENGTH_BLOCK))

    override fun openEditor() = event(PreviewSheetEvent.OpenItem(STRENGTH_BLOCK, 0))

    override fun openPickerFromEditor() = event(PreviewSheetEvent.OpenPickerFromItem)

    override fun search(query: String) = event(PreviewSheetEvent.Query(query))

    fun event(event: PreviewSheetEvent) {
      compose.runOnIdle { viewModel.onSheetEvent(event) }
      compose.waitForIdle()
    }

    /** Only the values of the saved state survive the end of the process. */
    fun recreate() {
      compose.runOnIdle {
        savedState = SavedStateHandle(savedState.keys().associateWith { savedState.get<Any>(it) })
        viewModel = create()
      }
      compose.waitForIdle()
    }

    private fun create() =
      WorkoutPreviewViewModel(
        workoutId = PreviewVmFixtures.record.id,
        workouts = workouts,
        catalog = catalog,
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

  private inner class RunPicker : PickerScreen {
    private val workouts =
      EditableRunWorkouts(
        FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(RunVmFixtures.WARMUP))),
      )
    val viewModel =
      WorkoutRunViewModel(
        workoutId = RunVmFixtures.ID,
        workouts = workouts,
        catalog = catalog,
        timer = FakeTimer(),
        savedState = SavedStateHandle(),
        text = { context.getString(it) },
        appScope = appScope,
      )

    val edits: List<WorkoutPlan>
      get() = workouts.edits.map { it.after }

    override fun openPicker() = event(RunAdjustEvent.OpenPicker(RunVmFixtures.AMRAP))

    override fun openEditor() = event(RunAdjustEvent.OpenItem(RunVmFixtures.STRENGTH, 0))

    override fun openPickerFromEditor() = event(RunAdjustEvent.OpenPickerFromItem)

    override fun search(query: String) = event(RunAdjustEvent.Query(query))

    private fun event(event: RunAdjustEvent) {
      compose.runOnIdle { viewModel.onAdjustEvent(event) }
      compose.waitForIdle()
    }
  }
}
