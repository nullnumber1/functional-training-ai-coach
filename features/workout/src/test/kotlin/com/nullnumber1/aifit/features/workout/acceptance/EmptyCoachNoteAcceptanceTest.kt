package com.nullnumber1.aifit.features.workout.acceptance

import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.ai.usecase.ReworkOutcome
import com.nullnumber1.aifit.core.ai.usecase.WorkoutReworker
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.preview.PREVIEW_CONTENT_COLUMN_TAG
import com.nullnumber1.aifit.features.workout.preview.PreviewActionTags
import com.nullnumber1.aifit.features.workout.preview.PreviewUiState
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.preview.vm.WorkoutPreviewRoute
import com.nullnumber1.aifit.features.workout.preview.vm.WorkoutPreviewViewModel
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The whole plan fits, so the gaps between its parts are not cut by the scroll. */
private const val NOTE_WINDOW = "w411dp-h1600dp-xhdpi"
private const val NOTE_PHONE = "w411dp-h891dp-xxhdpi"
private const val NOTE_NARROW = "w320dp-h891dp-xxhdpi"
private const val NOTE_EN = "Coach’s note"
private const val NOTE_RU = "Заметка тренера"
private const val NOTE_AWAY = "Synthetic Today"
private const val NOTE_TEXT = "First synthetic line.\nSecond synthetic line."

/** Acceptance tests of #715: a preview without a note has no "Coach note" card. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-$NOTE_WINDOW")
class EmptyCoachNoteAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val workouts = StoredPlan()

  @Test
  fun `a free run has no coach note`() {
    show(freeRun())

    assertNoCard()
  }

  @Test
  @Config(qualifiers = "ru-$NOTE_WINDOW")
  fun `a free run has no coach note in Russian`() {
    show(freeRun())

    assertNoCard()
  }

  @Test
  fun `a note of spaces and line breaks shows no card`() {
    show(coachPlan("   "))
    assertNoCard()

    listOf("\n", " \n ").forEach { blank ->
      change(blank)
      assertNoCard()
    }
  }

  @Test
  fun `a note of the coach is shown whole`() {
    show(coachPlan(NOTE_TEXT))

    assertCard(NOTE_EN)
  }

  @Test
  @Config(qualifiers = "ru-$NOTE_WINDOW")
  fun `a note of the coach is shown whole in Russian`() {
    show(coachPlan(NOTE_TEXT))

    assertCard(NOTE_RU)
  }

  @Test
  fun `no double gap is left in place of the card`() {
    show(coachPlan(""))

    val tiles = compose.onNodeWithTag(PREVIEW_CONTENT_COLUMN_TAG).fetchSemanticsNode()
    val first = block(0)
    val second = block(1)
    val expected = second.top - first.bottom
    val gap = first.top - tiles.boundsInRoot.bottom
    assertTrue(expected > 0f, "setup: the blocks have a gap")
    assertTrue(abs(gap - expected) <= 1f, "$gap px above the first block, $expected px below it")
  }

  @Test
  @Config(qualifiers = "en-$NOTE_PHONE")
  fun `the plan without a note fits an English phone`() = assertFits()

  @Test
  @Config(qualifiers = "en-$NOTE_PHONE", fontScale = 2f)
  fun `the plan without a note fits an English phone at double font`() = assertFits()

  @Test
  @Config(qualifiers = "ru-$NOTE_PHONE")
  fun `the plan without a note fits a Russian phone`() = assertFits()

  @Test
  @Config(qualifiers = "ru-$NOTE_PHONE", fontScale = 2f)
  fun `the plan without a note fits a Russian phone at double font`() = assertFits()

  @Test
  @Config(qualifiers = "ru-$NOTE_NARROW", fontScale = 2f)
  fun `the plan without a note fits a narrow Russian window at double font`() = assertFits()

  @Test
  fun `a free run opened again has no coach note`() {
    workouts.record.value = freeRun()
    var viewModel by mutableStateOf<WorkoutPreviewViewModel?>(newViewModel())
    compose.setContent {
      AppTheme {
        Surface {
          val shown = viewModel
          if (shown == null) Text(NOTE_AWAY)
          else WorkoutPreviewRoute(shown, onBack = { viewModel = null }, onOpenRun = {})
        }
      }
    }
    compose.waitForIdle()
    assertNoCard()

    compose.runOnIdle { viewModel = null }
    compose.waitForIdle()
    assertEquals(1, count(NOTE_AWAY), "setup: the preview is left")
    compose.runOnIdle { viewModel = newViewModel() }
    compose.waitForIdle()

    assertNoCard()
  }

  @Test
  fun `a restored free run shows no coach note in any frame`() {
    workouts.record.value = freeRun()
    val viewModel = newViewModel()
    compose.mainClock.autoAdvance = false
    compose.setContent {
      AppTheme { Surface { WorkoutPreviewRoute(viewModel, onBack = {}, onOpenRun = {}) } }
    }

    repeat(60) { frame ->
      assertEquals(0, count(NOTE_EN), "cards in frame $frame")
      compose.mainClock.advanceTimeByFrame()
    }

    assertNoCard()
  }

  @Test
  fun `a failed rework of a free run brings no card`() {
    show(freeRun(WorkoutStatus.Generated), failing)

    failRework()

    assertNoCard()
  }

  @Test
  fun `a failed rework keeps the note of the coach`() {
    show(coachPlan(NOTE_TEXT), failing)

    failRework()

    assertCard(NOTE_EN)
  }

  @Test
  fun `the card follows the note of the plan and the blocks keep their order`() {
    show(coachPlan(""))
    assertNoCard()

    change(NOTE_TEXT)
    assertCard(NOTE_EN)
    assertBlocksInOrder()

    change(" ")
    assertNoCard()
    assertBlocksInOrder()
  }

  private var shown: WorkoutPreviewViewModel? = null

  private val failing = WorkoutReworker { _, _ ->
    ReworkOutcome.Failed(AiFailureKind.Server, emptyList())
  }

  private fun show(
    record: WorkoutRecord,
    reworker: WorkoutReworker = PreviewVmFixtures.reworker,
  ) {
    workouts.record.value = record
    val viewModel = newViewModel(reworker)
    shown = viewModel
    compose.setContent {
      AppTheme { Surface { WorkoutPreviewRoute(viewModel, onBack = {}, onOpenRun = {}) } }
    }
    compose.waitForIdle()
  }

  private fun newViewModel(reworker: WorkoutReworker = PreviewVmFixtures.reworker) =
    PreviewVmFixtures.viewModel(workouts = workouts, reworker = reworker)

  private fun change(rationale: String) {
    compose.runOnIdle {
      workouts.record.update { it?.copy(plan = it.plan.copy(rationale = rationale)) }
    }
    compose.waitForIdle()
  }

  private fun failRework() {
    val viewModel = assertNotNull(shown)
    compose.runOnIdle {
      viewModel.onFeedbackChange("Make it shorter")
      viewModel.rework()
    }
    compose.waitForIdle()
    val content = viewModel.state.value as? PreviewUiState.Content
    assertNotNull(content?.reworkError, "setup: the rework failed")
  }

  private fun assertFits() {
    show(freeRun())

    assertNoCard()
    compose.assertLayoutInvariants(compose.onRoot())
  }

  private fun assertNoCard() {
    val content = compose.onAllNodesWithTag(PREVIEW_CONTENT_COLUMN_TAG).fetchSemanticsNodes()
    assertEquals(1, content.size, "setup: the plan is shown")
    assertEquals(0, count(NOTE_EN) + count(NOTE_RU), "cards of the coach")
  }

  private fun assertCard(title: String) {
    assertEquals(1, count(title), "cards \"$title\"")
    assertEquals(1, count(NOTE_TEXT), "texts of the note")
  }

  private fun assertBlocksInOrder() {
    val tops = coachPlan("").plan.blocks.indices.map { block(it).top }
    assertEquals(tops.sorted(), tops, "tops of the blocks")
    assertEquals(tops.size, tops.toSet().size, "tops of the blocks")
  }

  private fun block(index: Int) =
    compose.onNodeWithTag(PreviewActionTags.block(index)).fetchSemanticsNode().boundsInRoot

  private fun count(text: String): Int =
    compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().size

  private fun coachPlan(rationale: String): WorkoutRecord {
    val record = PreviewVmFixtures.record
    return record.copy(plan = record.plan.copy(rationale = rationale))
  }

  /** The plan that "Start a run" stores: one open For Time block and no note. */
  private fun freeRun(status: WorkoutStatus = WorkoutStatus.InProgress): WorkoutRecord {
    val run = Item("outdoor_run", null, 1, null, null, null, null, null, null, null)
    val timer = TimerSpec(null, null, null, null, null, null)
    val block = Block(BlockKind.Metcon, BlockFormat.ForTime, timer, listOf(run), null)
    return PreviewVmFixtures.record.copy(
      status = status,
      plan = WorkoutPlan("Run", "", 60, listOf(block)),
    )
  }
}

/** The stored workout; a test can change its plan while the preview is open. */
private class StoredPlan : WorkoutRepository by PreviewVmFixtures.workouts {
  val record = MutableStateFlow<WorkoutRecord?>(null)

  override fun observe(id: String): Flow<WorkoutRecord?> = record

  override suspend fun get(id: String): WorkoutRecord? = record.value
}
