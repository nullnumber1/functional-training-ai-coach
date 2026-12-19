package com.nullnumber1.aifit.features.workout.edit

import android.app.Application
import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.R as CoreUiR
import com.nullnumber1.aifit.core.ui.technique.TECHNIQUE_INFO_TAG
import com.nullnumber1.aifit.core.ui.theme.AppTheme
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The info button of the item sheet and of a picker row opens the shared technique sheet on both
 * hosts, without an Edit button, and closing it returns to the same draft or query.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class TechniqueFromSheetsRouteTest {

  @get:Rule val compose = createComposeRule()

  private val app: Application = ApplicationProvider.getApplicationContext()
  private val appScope = CoroutineScope(Dispatchers.Unconfined)

  @After
  fun tearDown() {
    appScope.cancel()
  }

  @Test
  fun `preview item sheet opens the draft technique and returns to the draft`() {
    val vm = renderPreview()
    compose.runOnIdle { vm.onSheetEvent(PreviewSheetEvent.OpenItem(1, 0)) }
    compose.waitForIdle()
    val draft = vm.sheet.value as PreviewSheet.ItemEdit

    openTechniqueAndAssertSheet()
    val technique = vm.sheet.value as PreviewSheet.Technique
    assertEquals("Back squat", technique.content.name)

    compose.runOnIdle { vm.onSheetEvent(PreviewSheetEvent.Dismiss) }
    compose.waitForIdle()
    assertEquals(draft, vm.sheet.value)
    compose.onNodeWithTag("item_exercise_name", useUnmergedTree = true).assertIsDisplayed()
  }

  @Test
  fun `preview picker row opens its technique and returns to the same query`() {
    val vm = renderPreview()
    compose.runOnIdle {
      vm.onSheetEvent(PreviewSheetEvent.OpenPicker(1))
      vm.onSheetEvent(PreviewSheetEvent.Query("squat"))
    }
    compose.waitForIdle()
    val picker = vm.sheet.value as PreviewSheet.ExercisePicker

    openTechniqueAndAssertSheet()
    assertTrue(vm.sheet.value is PreviewSheet.Technique)

    compose.runOnIdle { vm.onSheetEvent(PreviewSheetEvent.Dismiss) }
    compose.waitForIdle()
    assertEquals(picker, vm.sheet.value)
    compose.onNodeWithText("squat").assertIsDisplayed()
  }

  @Test
  fun `run item sheet opens the draft technique and returns to the draft`() {
    val vm = renderRun()
    compose.runOnIdle { vm.onAdjustEvent(RunAdjustEvent.OpenItem(RunVmFixtures.STRENGTH, 0)) }
    compose.waitForIdle()
    val draft = vm.sheet.value as RunSheet.ItemEdit

    openTechniqueAndAssertSheet()
    assertTrue(vm.sheet.value is RunSheet.Technique)

    compose.runOnIdle { vm.onAdjustEvent(RunAdjustEvent.DismissSheet) }
    compose.waitForIdle()
    assertEquals(draft, vm.sheet.value)
    compose.onNodeWithTag("item_exercise_name", useUnmergedTree = true).assertIsDisplayed()
  }

  @Test
  fun `run picker row opens its technique and returns to the same query`() {
    val vm = renderRun()
    compose.runOnIdle { vm.onAdjustEvent(RunAdjustEvent.OpenItem(RunVmFixtures.STRENGTH, 0)) }
    compose.waitForIdle()
    compose.runOnIdle {
      vm.onAdjustEvent(RunAdjustEvent.OpenPickerFromItem)
      vm.onAdjustEvent(RunAdjustEvent.Query("squat"))
    }
    compose.waitForIdle()
    val picker = vm.sheet.value as RunSheet.ExercisePicker

    openTechniqueAndAssertSheet()
    assertTrue(vm.sheet.value is RunSheet.Technique)

    compose.runOnIdle { vm.onAdjustEvent(RunAdjustEvent.DismissSheet) }
    compose.waitForIdle()
    assertEquals(picker, vm.sheet.value)
    compose.onNodeWithText("squat").assertIsDisplayed()
  }

  /** Taps the one visible info button; the shared sheet shows and offers no Edit button. */
  private fun openTechniqueAndAssertSheet() {
    compose.onNodeWithTag(TECHNIQUE_INFO_TAG).performClick()
    compose.waitForIdle()
    compose.onNodeWithText(app.getString(CoreUiR.string.technique_empty)).assertIsDisplayed()
    compose.onAllNodesWithText(app.getString(CoreUiR.string.technique_edit)).assertCountEquals(0)
  }

  private fun renderPreview(): WorkoutPreviewViewModel {
    val vm = PreviewVmFixtures.viewModel(appScope = appScope)
    compose.setContent {
      AppTheme { Surface { WorkoutPreviewRoute(vm, onBack = {}, onOpenRun = {}) } }
    }
    compose.waitForIdle()
    return vm
  }

  private fun renderRun(): WorkoutRunViewModel {
    val workouts =
      FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(RunVmFixtures.WARMUP)))
    val vm =
      WorkoutRunViewModel(
        RunVmFixtures.ID,
        EditableRunWorkouts(workouts),
        PreviewVmFixtures.catalog,
        FakeTimer(),
        SavedStateHandle(),
        app::getString,
        appScope = appScope,
      )
    compose.setContent {
      AppTheme { Surface { WorkoutRunRoute(vm, onOpenSummary = {}, onBack = {}) } }
    }
    compose.waitForIdle()
    return vm
  }
}
