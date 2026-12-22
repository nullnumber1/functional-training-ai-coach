package com.nullnumber1.aifit.features.workout.run.vm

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
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.removeItem
import com.nullnumber1.aifit.core.ui.technique.TECHNIQUE_SCROLL_TAG
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.run.ui.RunScreenState
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.STRENGTH
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.WARMUP
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val OPENED_NOTE = "Synthetic note of the opened exercise"
private const val NEXT_NOTE = "Synthetic note of the next exercise"

/** The dose and the note of an open technique while the plan changes under it. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WorkoutRunTechniqueDoseTest {
  @get:Rule val compose = createComposeRule()

  private val app: Application = ApplicationProvider.getApplicationContext()

  @Test
  fun `a plan that reaches the screen before the sheet lends no dose of the next exercise`() {
    val fake = FakeRunWorkouts(twoExercises())
    val workouts = LateSheetWorkouts(fake)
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
      AppTheme { Surface { WorkoutRunRoute(vm, onOpenSummary = {}, onBack = {}) } }
    }
    compose.waitForIdle()
    compose.runOnIdle { vm.onAdjustEvent(RunAdjustEvent.OpenTechniqueItem(STRENGTH, 0)) }
    compose.waitForIdle()
    assertTrue(sheetTexts().any { OPENED_NOTE in it }, "setup: the technique shows its own note")

    compose.runOnIdle {
      val record = checkNotNull(fake.flow.value)
      fake.flow.value = record.copy(plan = record.plan.removeItem(STRENGTH, 0))
    }
    compose.waitForIdle()

    val shown = assertIs<RunScreenState.Ready>(vm.state.value).run.block.items
    assertEquals(1, shown.size, "setup: the screen has the new plan")
    val technique = assertIs<RunSheet.Technique>(vm.sheet.value)
    assertEquals(0, technique.item, "setup: the sheet still has the old place")
    assertNoNextExercise()

    compose.runOnIdle { workouts.sheetPlan.complete(Unit) }
    compose.waitForIdle()

    assertEquals(-1, assertIs<RunSheet.Technique>(vm.sheet.value).item)
    assertNoNextExercise()
  }

  private fun assertNoNextExercise() {
    val texts = sheetTexts()
    assertTrue(texts.none { NEXT_NOTE in it || "22 reps" in it }, "the next exercise: $texts")
  }

  private fun sheetTexts(): List<String> =
    compose.onNodeWithTag(TECHNIQUE_SCROLL_TAG, useUnmergedTree = true).fetchSemanticsNode().texts()

  private fun SemanticsNode.texts(): List<String> =
    config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
      children.flatMap { it.texts() }

  private fun twoExercises(): WorkoutRecord {
    val record = RunVmFixtures.record(completedBlocks = setOf(WARMUP))
    val blocks = record.plan.blocks.toMutableList()
    val opened = newItem("back-squat").copy(reps = 11, note = OPENED_NOTE)
    val next = newItem("cat_cow").copy(reps = 22, note = NEXT_NOTE)
    blocks[STRENGTH] = blocks[STRENGTH].copy(items = listOf(opened, next))
    return record.copy(plan = record.plan.copy(blocks = blocks))
  }
}

/**
 * Two observers of one workout get a new plan in any order. Here the first one, the sheet
 * controller of the ViewModel, gets it only after [sheetPlan].
 */
private class LateSheetWorkouts(private val base: FakeRunWorkouts) : WorkoutRepository by base {
  val sheetPlan = CompletableDeferred<Unit>()
  private val firstPlan = base.flow.value?.plan
  private var observers = 0

  override fun observe(id: String): Flow<WorkoutRecord?> {
    val records = base.observe(id)
    if (observers++ > 0) return records
    return records.onEach { if (it?.plan != firstPlan) sheetPlan.await() }
  }
}
