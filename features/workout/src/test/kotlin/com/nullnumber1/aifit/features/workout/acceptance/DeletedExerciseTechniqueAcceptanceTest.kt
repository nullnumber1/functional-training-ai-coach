package com.nullnumber1.aifit.features.workout.acceptance

import android.app.Application
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.ui.technique.TECHNIQUE_SCROLL_TAG
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.run.vm.FakeRunWorkouts
import com.nullnumber1.aifit.features.workout.run.vm.FakeTimer
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustEvent
import com.nullnumber1.aifit.features.workout.run.vm.RunSheet
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.STRENGTH
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.WARMUP
import com.nullnumber1.aifit.features.workout.run.vm.WorkoutRunRoute
import com.nullnumber1.aifit.features.workout.run.vm.WorkoutRunViewModel
import com.nullnumber1.aifit.features.workout.run.vm.noOpAppScope
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** One exercise of the block; its dose and note belong to no other one. */
private enum class DosedExercise(val id: String, val title: String, val reps: Int) {
  Squat("back-squat", "Back squat", 11),
  Cow("cat_cow", "Cat cow", 22),
  Row("synthetic-row", "synthetic-row", 33);

  val dose = "$reps reps"
  val note = "Synthetic note of $id"

  fun item() = Item(id, null, 3, reps, null, null, null, null, null, note)
}

/**
 * Acceptance tests of #717, part 3: a technique that is open while an exercise is deleted never
 * takes the dose or the note of the exercise that moved into another place.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class DeletedExerciseTechniqueAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val app: Application = ApplicationProvider.getApplicationContext()
  private lateinit var workouts: HeldRunWorkouts
  private lateinit var viewModel: WorkoutRunViewModel

  @Test
  fun `the technique from the sheet of a deleted exercise with another one after it`() {
    show(DosedExercise.Squat, DosedExercise.Cow, DosedExercise.Row)
    delete(0)
    send(RunAdjustEvent.OpenTechniqueFromItem)

    store()

    assertTechniqueOf(DosedExercise.Squat)
  }

  @Test
  fun `the technique from the sheet of a deleted last exercise`() {
    show(DosedExercise.Row, DosedExercise.Cow, DosedExercise.Squat)
    delete(2)
    send(RunAdjustEvent.OpenTechniqueFromItem)

    store()

    assertTechniqueOf(DosedExercise.Squat)
  }

  @Test
  fun `the technique from the plan of a deleted exercise with another one after it`() {
    show(DosedExercise.Squat, DosedExercise.Cow, DosedExercise.Row)
    delete(0)
    openFromPlan(0)

    store()

    assertTechniqueOf(DosedExercise.Squat)
  }

  @Test
  fun `the technique from the plan of a deleted last exercise`() {
    show(DosedExercise.Row, DosedExercise.Cow, DosedExercise.Squat)
    delete(2)
    openFromPlan(2)

    store()

    assertTechniqueOf(DosedExercise.Squat)
  }

  @Test
  fun `the technique from the plan of an exercise that moved`() {
    show(DosedExercise.Squat, DosedExercise.Cow, DosedExercise.Row)
    delete(0)
    openFromPlan(1)

    store()

    assertTechniqueOf(DosedExercise.Cow)
  }

  private fun show(vararg exercises: DosedExercise) {
    val record = RunVmFixtures.record(completedBlocks = setOf(WARMUP))
    val blocks = record.plan.blocks.toMutableList()
    blocks[STRENGTH] = blocks[STRENGTH].copy(items = exercises.map { it.item() })
    val plan = record.plan.copy(blocks = blocks)
    workouts = HeldRunWorkouts(FakeRunWorkouts(record.copy(plan = plan)))
    viewModel =
      WorkoutRunViewModel(
        RunVmFixtures.ID,
        workouts,
        PreviewVmFixtures.catalog,
        FakeTimer(),
        SavedStateHandle(),
        app::getString,
        appScope = noOpAppScope,
      )
    compose.setContent {
      AppTheme { Surface { WorkoutRunRoute(viewModel, onOpenSummary = {}, onBack = {}) } }
    }
    compose.waitForIdle()
  }

  /** Taps Delete in Adjust; the store has not answered yet, and the old plan is still visible. */
  private fun delete(item: Int) {
    send(RunAdjustEvent.Open)
    send(RunAdjustEvent.OpenItem(STRENGTH, item))
    compose.runOnIdle {
      assertIs<RunSheet.ItemEdit>(viewModel.sheet.value, "setup: the exercise is open")
      workouts.holdCommits()
    }
    send(RunAdjustEvent.DeleteItem(STRENGTH, item))
    assertEquals(0, workouts.edits.size, "setup: the delete is being written")
  }

  /** Leaves Adjust and taps the exercise in the plan of the run screen. */
  private fun openFromPlan(item: Int) {
    send(RunAdjustEvent.Dismiss)
    send(RunAdjustEvent.OpenTechniqueItem(STRENGTH, item))
  }

  private fun store() {
    compose.runOnIdle {
      assertIs<RunSheet.Technique>(viewModel.sheet.value, "setup: the technique is open")
      workouts.releaseCommits()
    }
    compose.waitForIdle()
    assertEquals(1, workouts.edits.size, "setup: the delete is stored")
  }

  private fun assertTechniqueOf(shown: DosedExercise) {
    val texts =
      compose
        .onNodeWithTag(TECHNIQUE_SCROLL_TAG, useUnmergedTree = true)
        .fetchSemanticsNode()
        .texts()
    assertTrue(shown.title in texts, "the technique of ${shown.title} is gone: $texts")
    DosedExercise.entries
      .filter { it != shown }
      .forEach { other ->
        assertTrue(texts.none { other.dose in it }, "the dose of ${other.title}: $texts")
        assertTrue(texts.none { other.note in it }, "the note of ${other.title}: $texts")
      }
  }

  private fun SemanticsNode.texts(): List<String> =
    config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
      children.flatMap { it.texts() }

  private fun send(event: RunAdjustEvent) {
    compose.runOnIdle { viewModel.onAdjustEvent(event) }
    compose.waitForIdle()
  }
}
