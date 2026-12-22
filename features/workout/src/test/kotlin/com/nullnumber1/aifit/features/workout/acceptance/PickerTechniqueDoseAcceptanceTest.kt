package com.nullnumber1.aifit.features.workout.acceptance

import android.app.Application
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.withItem
import com.nullnumber1.aifit.core.ui.label.doseText
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.edit.ExerciseOption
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
import kotlin.test.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val PLAN_NOTE = "Synthetic note of the planned exercise"

/** Acceptance test of #685: the technique of a picker row never borrows the dose of a plan row. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class PickerTechniqueDoseAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val app: Application = ApplicationProvider.getApplicationContext()
  private var plannedDose: String? = null

  @Test
  fun `a technique opened from the picker during a write shows no dose or note of the plan`() {
    val record = RunVmFixtures.record(completedBlocks = setOf(WARMUP))
    val item = record.plan.blocks[STRENGTH].items[0].copy(note = PLAN_NOTE)
    val plan = record.plan.withItem(STRENGTH, 0, item)
    val workouts = HeldRunWorkouts(FakeRunWorkouts(record.copy(plan = plan)))
    val vm =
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
      AppTheme {
        plannedDose = doseText(item)
        Surface { WorkoutRunRoute(vm, onOpenSummary = {}, onBack = {}) }
      }
    }
    compose.waitForIdle()
    val dose = assertNotNull(plannedDose, "setup: the planned exercise has a dose")
    // The run screen behind the sheet may show the same texts, so only new ones count.
    val before = shown(dose) to shown(PLAN_NOTE)

    send(vm, RunAdjustEvent.OpenItem(STRENGTH, 0))
    compose.runOnIdle { workouts.holdWrites() }
    send(vm, RunAdjustEvent.SaveItem(STRENGTH, 0, item))
    send(vm, RunAdjustEvent.OpenPickerFromItem)
    val picked = ExerciseOption("cat_cow", "Cat cow", MovementPattern.Mobility)
    send(vm, RunAdjustEvent.OpenTechniqueFromOption(picked))
    compose.runOnIdle {
      assertIs<RunSheet.Technique>(vm.sheet.value, "setup: the technique is open")
      workouts.releaseWrites()
    }
    compose.waitForIdle()

    assertEquals(1, workouts.edits.size)
    assertEquals(before, shown(dose) to shown(PLAN_NOTE))
  }

  private fun send(vm: WorkoutRunViewModel, event: RunAdjustEvent) {
    compose.runOnIdle { vm.onAdjustEvent(event) }
    compose.waitForIdle()
  }

  private fun shown(text: String): Int =
    compose
      .onAllNodesWithText(text, substring = true, useUnmergedTree = true)
      .fetchSemanticsNodes()
      .size
}
