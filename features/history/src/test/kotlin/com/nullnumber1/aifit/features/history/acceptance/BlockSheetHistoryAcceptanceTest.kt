package com.nullnumber1.aifit.features.history.acceptance

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.EditSource
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.features.history.vm.FakeWorkouts
import com.nullnumber1.aifit.features.history.vm.HistoryDetailRoute
import com.nullnumber1.aifit.features.history.vm.HistoryDetailViewModel
import com.nullnumber1.aifit.features.history.vm.HistoryDetailVmState
import com.nullnumber1.aifit.features.history.vm.completedWorkout
import com.nullnumber1.aifit.features.history.vm.historyZone
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Instant
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private fun sheetPlan(vararg metcon: Item): WorkoutPlan {
  val strength = sheetBlock(BlockKind.Strength, sheetItem("synthetic_press"))
  val blocks =
    if (metcon.isEmpty()) listOf(strength)
    else listOf(strength, sheetBlock(BlockKind.Metcon, *metcon))
  return WorkoutPlan("Synthetic session", "", 40, blocks)
}

private fun sheetBlock(kind: BlockKind, vararg items: Item) =
  Block(
    kind,
    BlockFormat.Sets,
    TimerSpec(null, null, null, null, null, null),
    items.toList(),
    null,
  )

/** A finished workout whose plan went through [plans], one saved edit per step. */
private fun workoutEdited(vararg plans: WorkoutPlan): WorkoutRecord =
  completedWorkout.copy(
    plan = plans.last(),
    setLogs = emptyList(),
    metconResults = emptyList(),
    completedBlocks = emptySet(),
    edits =
      plans.toList().zipWithNext().mapIndexed { index, (before, after) ->
        Edit(
          Instant.fromEpochMilliseconds(1_796_000_060_000L + index * 60_000L),
          EditSource.Manual,
          null,
          before,
          after,
        )
      },
  )

/** The metcon is added with box jumps; a later edit replaces them with swings. */
private val withAddedBlock =
  workoutEdited(
    sheetPlan(),
    sheetPlan(sheetItem(SHEET_JUMP_ID)),
    sheetPlan(sheetItem(SHEET_SWING_ID)),
  )

/** The removed metcon has a catalog exercise, a suggested one and one the catalog has lost. */
private val withRemovedBlock =
  workoutEdited(
    sheetPlan(
      sheetItem(SHEET_JUMP_ID),
      sheetItem(null, suggested = suggestedSled),
      sheetItem(SHEET_GHOST_ID, sets = 4, reps = 9),
    ),
    sheetPlan(),
  )

/** Acceptance tests of #627 on History detail: a block in the edit log opens its exercises. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class BlockSheetHistoryAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `an added block opens the exercises of its own edit`() {
    show(withAddedBlock)
    assertEquals(1, compose.blockEntryCount())
    compose.blockEntry(0).assertHasClickAction()

    compose.openBlock(0)

    compose.assertSheetShows(SHEET_JUMP)
    compose.assertSheetLacks(SHEET_SWING)
  }

  @Test
  fun `a removed block opens the exercises that were removed`() {
    show(withRemovedBlock)
    assertEquals(1, compose.blockEntryCount())
    compose.blockEntry(0).assertHasClickAction()

    compose.openBlock(0)

    compose.assertSheetShows(SHEET_JUMP)
    compose.assertSheetShows(SHEET_SLED)
  }

  @Test
  fun `an exercise the catalog has lost shows its fallback name and dose`() {
    show(withRemovedBlock)

    compose.openBlock(0)

    compose.assertSheetShows(SHEET_GHOST_ID)
    val texts = compose.sheetTexts().joinToString(" ")
    assertTrue("4" in texts && "9" in texts, "the dose is missing: $texts")
  }

  @Test
  fun `a removed exercise opens its technique steps`() {
    show(withRemovedBlock)
    compose.openBlock(0)

    compose.openExercise(SHEET_JUMP)

    compose.assertSheetShows(SHEET_JUMP_STEP)
  }

  @Test
  fun `a suggested exercise shows the description and Back leads to the same place`() {
    show(withRemovedBlock)
    compose.blockEntry(0).performScrollTo()
    compose.waitForIdle()
    val place = compose.screenScroll()
    compose.openBlock(0)
    compose.assertSheetLacks(SHEET_SLED_NOTE)

    compose.openExercise(SHEET_SLED)
    compose.assertSheetShows(SHEET_SLED_NOTE)

    compose.pressBackInSheet()
    assertEquals(1, openWindows())
    compose.assertSheetShows(SHEET_JUMP)
    compose.assertSheetLacks(SHEET_SLED_NOTE)

    compose.pressBackInSheet()
    assertEquals(0, openWindows())
    assertEquals(place, compose.screenScroll())
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `the exercise names are Russian in the Russian app`() {
    show(withRemovedBlock, TextLanguage.RU)

    compose.openBlock(0)

    compose.assertSheetShows(SHEET_JUMP_RU)
  }

  @Test
  fun `two taps on a block open one sheet and one Back closes it`() {
    show(withRemovedBlock)

    compose.tapBlockTwice(0)
    assertEquals(1, openWindows())
    compose.pressBackInSheet()

    assertEquals(0, openWindows())
  }

  @Test
  fun `process death with an open sheet restores the workout`() {
    // Not a snapshot state: the new process gets the new ViewModel together with the saved state.
    var current = detail(FakeWorkouts(listOf(withRemovedBlock)))
    val restoration = StateRestorationTester(compose)
    restoration.setContent { BlockSheetHost { HistoryDetailRoute(current, onBack = {}) } }
    compose.waitForIdle()
    compose.openBlock(0)

    val restored = detail(FakeWorkouts(listOf(withRemovedBlock)))
    current = restored
    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()

    assertIs<HistoryDetailVmState.Content>(restored.state.value)
    if (openWindows() > 0) compose.pressBackInSheet()
    assertEquals(0, openWindows())
    compose.openBlock(0)
    compose.assertSheetShows(SHEET_JUMP)
  }

  @Test
  fun `deleting the workout with an open sheet leaves the screen once`() {
    val workouts = FakeWorkouts(listOf(withRemovedBlock))
    val viewModel = detail(workouts)
    var shown by mutableStateOf(true)
    var backs = 0
    compose.setContent {
      BlockSheetHost {
        if (shown) {
          HistoryDetailRoute(
            viewModel,
            onBack = {
              backs++
              shown = false
            },
          )
        }
      }
    }
    compose.waitForIdle()
    compose.openBlock(0)

    compose.runOnIdle {
      viewModel.requestDelete()
      viewModel.confirmDelete()
    }
    compose.waitForIdle()

    assertEquals(listOf(withRemovedBlock.id), workouts.deletions)
    assertEquals(1, backs)
    assertEquals(0, openWindows())
  }

  private fun show(record: WorkoutRecord, language: TextLanguage = TextLanguage.EN) {
    val viewModel = detail(FakeWorkouts(listOf(record)), language)
    compose.setContent { BlockSheetHost { HistoryDetailRoute(viewModel, onBack = {}) } }
    compose.waitForIdle()
  }

  private fun detail(workouts: FakeWorkouts, language: TextLanguage = TextLanguage.EN) =
    HistoryDetailViewModel(withRemovedBlock.id, workouts, SheetCatalog(language), historyZone)
}
