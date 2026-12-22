package com.nullnumber1.aifit.features.summary.acceptance

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.features.summary.SummaryReducer.Event
import com.nullnumber1.aifit.features.summary.vm.SummaryPreviewFixtures
import com.nullnumber1.aifit.features.summary.vm.SummaryRoute
import com.nullnumber1.aifit.features.summary.vm.SummaryViewModel
import com.nullnumber1.aifit.features.summary.vm.SummaryVmUiState
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val NOTE = "Synthetic note."

private fun sheetBlock(kind: BlockKind, item: Item) =
  Block(
    kind,
    BlockFormat.Sets,
    TimerSpec(null, null, null, null, null, null),
    listOf(item),
    null,
  )

/** Two strength blocks with different exercises, a metcon and a block with an unknown exercise. */
private val sheetRecord: WorkoutRecord =
  SummaryPreviewFixtures.record.copy(
    plan =
      WorkoutPlan(
        "Synthetic session",
        "",
        40,
        listOf(
          sheetBlock(BlockKind.Strength, sheetItem(SHEET_JUMP_ID)),
          sheetBlock(BlockKind.Strength, sheetItem(SHEET_SWING_ID)),
          sheetBlock(BlockKind.Metcon, sheetItem(null, suggested = suggestedSled)),
          sheetBlock(BlockKind.Mobility, sheetItem(SHEET_GHOST_ID, sets = 4, reps = 9)),
        ),
      ),
  )

private object SheetWorkouts : WorkoutRepository by SummaryPreviewFixtures.workouts {
  override suspend fun get(id: String): WorkoutRecord? = sheetRecord.takeIf { it.id == id }
}

/** Acceptance tests of #627 on Summary: a block title opens the exercises of that block. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class BlockSheetSummaryAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val appScope = CoroutineScope(Dispatchers.Unconfined)

  @After
  fun tearDown() {
    appScope.cancel()
  }

  @Test
  fun `every block title opens a sheet`() {
    show()

    assertEquals(sheetRecord.plan.blocks.size, compose.blockEntryCount())
    repeat(sheetRecord.plan.blocks.size) { compose.blockEntry(it).assertHasClickAction() }
  }

  @Test
  fun `two blocks of one kind open their own exercises`() {
    show()

    compose.openBlock(0)
    compose.assertSheetShows(SHEET_JUMP)
    compose.assertSheetLacks(SHEET_SWING)
    compose.pressBackInSheet()

    compose.openBlock(1)
    compose.assertSheetShows(SHEET_SWING)
    compose.assertSheetLacks(SHEET_JUMP)
  }

  @Test
  fun `the feedback survives opening and closing a sheet`() {
    val viewModel = show()
    giveFeedback(viewModel)

    compose.openBlock(1)
    compose.pressBackInSheet()

    assertEquals(0, openWindows())
    assertFeedback(viewModel)
  }

  @Test
  fun `an exercise opens its technique and Back leads through the sheet to the same place`() {
    show()
    compose.blockEntry(2).performScrollTo()
    compose.waitForIdle()
    val place = compose.screenScroll()
    compose.openBlock(2)
    compose.assertSheetLacks(SHEET_SLED_NOTE)

    compose.openExercise(SHEET_SLED)
    compose.assertSheetShows(SHEET_SLED_NOTE)

    compose.pressBackInSheet()
    assertEquals(1, openWindows())
    compose.assertSheetShows(SHEET_SLED)
    compose.assertSheetLacks(SHEET_SLED_NOTE)

    compose.pressBackInSheet()
    assertEquals(0, openWindows())
    assertEquals(place, compose.screenScroll())
  }

  @Test
  fun `a catalog exercise opens its technique steps`() {
    show()
    compose.openBlock(0)

    compose.openExercise(SHEET_JUMP)

    compose.assertSheetShows(SHEET_JUMP_STEP)
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `the exercise names are Russian in the Russian app`() {
    show(sheetViewModel(language = TextLanguage.RU))

    compose.openBlock(0)

    compose.assertSheetShows(SHEET_JUMP_RU)
  }

  @Test
  fun `an exercise outside the catalog keeps its dose and does not break the sheet`() {
    show()

    compose.openBlock(3)

    val texts = compose.sheetTexts().joinToString(" ")
    assertTrue("4" in texts && "9" in texts, "the dose is missing: $texts")
  }

  @Test
  fun `two taps on a title open one sheet and one Back closes it`() {
    show()

    compose.tapBlockTwice(0)
    assertEquals(1, openWindows())
    compose.pressBackInSheet()

    assertEquals(0, openWindows())
  }

  @Test
  fun `a rating button rates the block and opens nothing`() {
    val viewModel = show()

    val hard = compose.onAllNodesWithText("Hard")
    assertEquals(sheetRecord.plan.blocks.size, hard.fetchSemanticsNodes().size)
    hard[1].performScrollTo().performClick()
    compose.waitForIdle()

    assertEquals(0, openWindows())
    assertEquals(
      listOf(null, BlockRating.Hard, null, null),
      viewModel.ready().blocks.map { it.rating },
    )
  }

  @Test
  fun `process death with an open sheet restores the feedback`() {
    val savedState = SavedStateHandle()
    val killed = sheetViewModel(savedState)
    // Not a snapshot state: the new process gets the new ViewModel together with the saved state.
    var current = killed
    val restoration = StateRestorationTester(compose)
    restoration.setContent { BlockSheetHost { SummaryRoute(current, onDone = {}) } }
    compose.waitForIdle()
    giveFeedback(killed)
    compose.openBlock(0)

    val restored = sheetViewModel(savedState)
    current = restored
    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()

    assertFeedback(restored)
    // The sheet may be restored or closed, but it must not hide or break the screen for good.
    if (openWindows() > 0) compose.pressBackInSheet()
    assertEquals(0, openWindows())
    compose.openBlock(0)
    compose.assertSheetShows(SHEET_JUMP)
  }

  private fun show(viewModel: SummaryViewModel = sheetViewModel()): SummaryViewModel {
    compose.setContent { BlockSheetHost { SummaryRoute(viewModel, onDone = {}) } }
    compose.waitForIdle()
    return viewModel
  }

  private fun sheetViewModel(
    savedState: SavedStateHandle = SavedStateHandle(),
    language: TextLanguage = TextLanguage.EN,
  ) =
    SummaryViewModel(
      workoutId = sheetRecord.id,
      workouts = SheetWorkouts,
      journal = SummaryPreviewFixtures.journal,
      clock = Clock.System,
      zone = ZoneId.of("UTC"),
      savedStateHandle = savedState,
      appScope = appScope,
      dictation = SummaryPreviewFixtures.dictation,
      speechModels = SummaryPreviewFixtures.speechModels,
      catalog = SheetCatalog(language),
    )

  private fun giveFeedback(viewModel: SummaryViewModel) {
    compose.runOnIdle {
      viewModel.onEvent(Event.EffortChanged(7))
      viewModel.onEvent(Event.BlockRatingChanged(1, BlockRating.Hard))
      viewModel.onEvent(Event.HowItWentChanged(NOTE))
    }
    compose.waitForIdle()
  }

  private fun assertFeedback(viewModel: SummaryViewModel) {
    val summary = viewModel.ready()
    assertEquals(7, summary.effort)
    assertEquals(listOf(null, BlockRating.Hard, null, null), summary.blocks.map { it.rating })
    assertEquals(NOTE, summary.howItWent)
  }

  private fun SummaryViewModel.ready() = (state.value as SummaryVmUiState.Ready).summary
}
