package com.nullnumber1.aifit.features.workout.technique

import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.ui.technique.TECHNIQUE_SCROLL_TAG
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.preview.vm.WorkoutPreviewRoute
import com.nullnumber1.aifit.features.workout.run.vm.EditableRunWorkouts
import com.nullnumber1.aifit.features.workout.run.vm.FakeRunWorkouts
import com.nullnumber1.aifit.features.workout.run.vm.FakeTimer
import com.nullnumber1.aifit.features.workout.run.vm.RecordingReworker
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures
import com.nullnumber1.aifit.features.workout.run.vm.WorkoutRunRoute
import com.nullnumber1.aifit.features.workout.run.vm.WorkoutRunViewModel
import com.nullnumber1.aifit.features.workout.run.vm.noOpAppScope
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Route-level taps: a plan row and any run position open the same technique sheet (F12). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class TechniqueRouteTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `preview row tap shows the sheet and its edit button`() {
    compose.setContent {
      AppTheme { Surface { WorkoutPreviewRoute(PreviewVmFixtures.viewModel(), {}, {}) } }
    }
    compose.waitForIdle()

    compose.onAllNodes(hasText("Cat cow") and hasClickAction())[0].performClick()
    compose.waitForIdle()

    compose.onNodeWithTag(TECHNIQUE_SCROLL_TAG).assertIsDisplayed()
    // The plan row and the sheet title both carry the exercise name.
    compose.onAllNodesWithText("Cat cow").assertCountEquals(2)
    compose.onNodeWithText("Edit").assertIsDisplayed()
    compose.onNodeWithText("No description for this exercise yet").assertIsDisplayed()
  }

  @Test
  fun `a locked preview row shows the sheet without an edit button`() {
    val record = PreviewVmFixtures.record.copy(completedBlocks = setOf(0))
    val workouts =
      object : WorkoutRepository by PreviewVmFixtures.workouts {
        override fun observe(id: String): Flow<WorkoutRecord?> = flowOf(record)
      }
    val vm = PreviewVmFixtures.viewModel(workouts = workouts)
    compose.setContent { AppTheme { Surface { WorkoutPreviewRoute(vm, {}, {}) } } }
    compose.waitForIdle()

    compose.onAllNodes(hasText("Cat cow") and hasClickAction())[0].performClick()
    compose.waitForIdle()

    compose.onNodeWithTag(TECHNIQUE_SCROLL_TAG).assertIsDisplayed()
    compose.onAllNodesWithText("Edit").assertCountEquals(0)
  }

  @Test
  fun `a non current run position opens its own technique sheet`() {
    val base = RunVmFixtures.record(completedBlocks = setOf(RunVmFixtures.WARMUP))
    val template = base.plan.blocks[RunVmFixtures.STRENGTH].items[0]
    val items =
      listOf("back-squat", "second-movement", "third-movement").map {
        template.copy(exerciseId = it)
      }
    val record =
      base.copy(
        plan =
          base.plan.copy(
            blocks =
              base.plan.blocks.mapIndexed { index, block ->
                if (index == RunVmFixtures.STRENGTH) block.copy(items = items) else block
              },
          ),
      )
    val vm =
      WorkoutRunViewModel(
        RunVmFixtures.ID,
        EditableRunWorkouts(FakeRunWorkouts(record)),
        routeCatalog,
        FakeTimer(),
        SavedStateHandle(),
        { "Workout unavailable" },
        reworker = RecordingReworker(),
        appScope = noOpAppScope,
      )
    compose.setContent {
      AppTheme { Surface { WorkoutRunRoute(vm, onOpenSummary = {}, onBack = {}) } }
    }
    compose.waitForIdle()

    compose.runOnIdle {
      vm.onAdjustEvent(
        com.nullnumber1.aifit.features.workout.run.vm.RunAdjustEvent.OpenTechniqueItem(
          RunVmFixtures.STRENGTH,
          2,
        ),
      )
    }
    compose.waitForIdle()

    compose.onNodeWithTag(TECHNIQUE_SCROLL_TAG).assertIsDisplayed()
    assertTrue(compose.onAllNodesWithText("Third movement").fetchSemanticsNodes().isNotEmpty())
    compose.onNodeWithText("Edit").assertIsDisplayed()
  }
}

/** Three synthetic catalog entries with distinct names and steps; no network or real assets. */
private val routeCatalog: CatalogRepository =
  object : CatalogRepository by PreviewVmFixtures.catalog {
    override fun observeAll(): Flow<List<Exercise>> =
      flowOf(
        listOf(
          Exercise(
            ExerciseId("back-squat"),
            "Back squat",
            MovementPattern.Squat,
            emptyList(),
            instructions = listOf("Brace your core."),
          ),
          Exercise(
            ExerciseId("second-movement"),
            "Second movement",
            MovementPattern.Hinge,
            emptyList(),
            instructions = listOf("Hinge at the hips."),
          ),
          Exercise(
            ExerciseId("third-movement"),
            "Third movement",
            MovementPattern.Core,
            emptyList(),
            instructions = listOf("Third step."),
          ),
        ),
      )
  }
