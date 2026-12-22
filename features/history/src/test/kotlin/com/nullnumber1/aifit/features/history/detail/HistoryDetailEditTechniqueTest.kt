package com.nullnumber1.aifit.features.history.detail

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.EditSource
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.ui.R as CoreR
import com.nullnumber1.aifit.core.ui.component.BlockSummary
import com.nullnumber1.aifit.core.ui.technique.TECHNIQUE_SCROLL_TAG
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.Sizes
import com.nullnumber1.aifit.features.history.R
import com.nullnumber1.aifit.features.history.vm.FakeCatalog
import com.nullnumber1.aifit.features.history.vm.FakeWorkouts
import com.nullnumber1.aifit.features.history.vm.HistoryDetailRoute
import com.nullnumber1.aifit.features.history.vm.HistoryDetailViewModel
import com.nullnumber1.aifit.features.history.vm.HistoryDetailVmState
import com.nullnumber1.aifit.features.history.vm.completedWorkout
import com.nullnumber1.aifit.features.history.vm.historyZone
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val BENCH_STEP = "Lower the bar to the chest"
private const val PUSH_UP_STEP = "Keep the body in one line"
private const val TREADMILL_STEP = "Start the belt at a walking pace"
private const val TREADMILL_IMAGE = "exercises/treadmill_run/0.jpg"
private const val SLED_NOTE = "Synthetic sled description"
private const val PUSH_UP_NOTE = "Slow tempo"
private const val UNKNOWN_ID = "ghost_lift"

private val timer = TimerSpec(null, null, null, null, null, null)

private fun item(id: String?, sets: Int? = 3, note: String? = null, new: NewExercise? = null) =
  Item(id, new, sets, 8, null, null, null, null, null, note)

private fun plan(vararg blocks: Block) = WorkoutPlan("Synthetic edits", "", 40, blocks.toList())

private fun strength(vararg items: Item) =
  Block(BlockKind.Strength, BlockFormat.Sets, timer, items.toList(), null)

private val sled =
  NewExercise("Sled push", MovementPattern.Locomotion, listOf(Equipment.Bodyweight), SLED_NOTE)

/** Before: bench press. Edit 0 swaps it for push-up and cuts its sets (change 0 and 1). */
private val first = plan(strength(item("bench")))
private val second = plan(strength(item("pushup", sets = 2)))

/**
 * Edit 1: the push-up gets a note (0), a proposed sled push (1) and an id outside the catalog (2)
 * are added, and a metcon block is added (3).
 */
private val third =
  plan(
    strength(
      item("pushup", sets = 2, note = PUSH_UP_NOTE),
      item(null, new = sled),
      item(UNKNOWN_ID),
    ),
    Block(BlockKind.Metcon, BlockFormat.ForTime, timer, listOf(item("bench")), null),
  )

private val editedWorkout: WorkoutRecord =
  completedWorkout.copy(
    plan = third,
    setLogs = emptyList(),
    metconResults = emptyList(),
    completedBlocks = emptySet(),
    edits =
      listOf(
        Edit(
          Instant.fromEpochMilliseconds(1_796_000_060_000L),
          EditSource.Manual,
          null,
          first,
          second,
        ),
        Edit(
          Instant.fromEpochMilliseconds(1_796_000_120_000L),
          EditSource.Manual,
          null,
          second,
          third,
        ),
      ),
  )

private val catalog =
  FakeCatalog(
    listOf(
      Exercise(
        ExerciseId("bench"),
        "Bench press",
        MovementPattern.PushHorizontal,
        listOf(Equipment.Barbell),
        instructions = listOf(BENCH_STEP),
      ),
      Exercise(
        ExerciseId("pushup"),
        "Push-up",
        MovementPattern.PushHorizontal,
        listOf(Equipment.Bodyweight),
        instructions = listOf(PUSH_UP_STEP),
      ),
      Exercise(
        ExerciseId("treadmill_run"),
        "Treadmill run",
        MovementPattern.Locomotion,
        listOf(Equipment.Treadmill),
        instructions = listOf(TREADMILL_STEP),
        images = listOf(TREADMILL_IMAGE),
      ),
    ),
  )

/** Every exercise name in the edit log opens the shared technique sheet of that exercise (#443). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class HistoryDetailEditTechniqueTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `the swapped-to name opens its own exercise without a dose`() {
    show(editedWorkout)

    open(editNameTag(0, 0, EditNameSide.To))

    val texts = sheetTexts()
    assertTrue("Push-up" in texts, "$texts")
    assertTrue(PUSH_UP_STEP in texts, "$texts")
    assertFalse(BENCH_STEP in texts, "$texts")
    // Opened from the log, the sheet shows no dose line.
    assertTrue(texts.none { it.contains("sets") }, "$texts")
  }

  @Test
  fun `the swapped-from name opens the replaced exercise`() {
    show(editedWorkout)

    open(editNameTag(0, 0, EditNameSide.From))

    val texts = sheetTexts()
    assertTrue("Bench press" in texts, "$texts")
    assertTrue(BENCH_STEP in texts, "$texts")
    assertFalse(PUSH_UP_STEP in texts, "$texts")
  }

  @Test
  fun `the dose change title opens the exercise whose dose changed`() {
    show(editedWorkout)

    open(editNameTag(0, 1, EditNameSide.To))

    val texts = sheetTexts()
    assertTrue("Push-up" in texts, "$texts")
    assertTrue(PUSH_UP_STEP in texts, "$texts")
  }

  @Test
  fun `the exercise changed row is one button showing the new note`() {
    show(editedWorkout)

    val row = compose.onNodeWithTag(editNameTag(1, 0, EditNameSide.To))
    assertButton(row, "Push-up")
    assertEquals(
      listOf(label(R.string.history_detail_edit_exercise_changed, "Push-up")),
      row.fetchSemanticsNode().config[SemanticsProperties.Text].map { it.text },
    )
    open(editNameTag(1, 0, EditNameSide.To))

    val texts = sheetTexts()
    assertTrue(PUSH_UP_STEP in texts, "$texts")
    assertTrue(PUSH_UP_NOTE in texts, "$texts")
  }

  @Test
  fun `a proposed exercise opens a sheet with its own name and description`() {
    show(editedWorkout)

    open(editNameTag(1, 1, EditNameSide.To))

    val texts = sheetTexts()
    assertTrue("Sled push" in texts, "$texts")
    assertTrue(SLED_NOTE in texts, "$texts")
    // No steps: the description is the only body, so the empty-steps line is not shown either.
    assertEquals(listOf("Sled push", SLED_NOTE), texts)
  }

  @Test
  fun `an id outside the catalog opens a sheet titled as its row`() {
    show(editedWorkout)

    open(editNameTag(1, 2, EditNameSide.To))

    assertTrue(UNKNOWN_ID in sheetTexts(), "${sheetTexts()}")
    compose.onAllNodesWithText(label(CoreR.string.technique_empty)).assertCountEquals(1)
  }

  @Test
  fun `every name and every block is a touch-target button`() {
    show(editedWorkout)

    assertButton(compose.onNodeWithTag(editNameTag(0, 0, EditNameSide.From)), "Bench press")
    assertButton(compose.onNodeWithTag(editNameTag(0, 0, EditNameSide.To)), "Push-up")
    assertButton(compose.onNodeWithTag(editNameTag(0, 1, EditNameSide.To)), "Push-up")
    assertButton(compose.onNodeWithTag(editNameTag(1, 1, EditNameSide.To)), "Sled push")
    assertButton(compose.onNodeWithTag(editNameTag(1, 2, EditNameSide.To)), UNKNOWN_ID)

    // The added block (change 3 of edit 1) opens its exercises, not a technique (#627).
    compose.onAllNodesWithTag(editNameTag(1, 3, EditNameSide.To)).assertCountEquals(0)
    compose
      .onAllNodesWithContentDescription(label(R.string.history_detail_edit_block_added))
      .assertCountEquals(1)
    val block = label(CoreR.string.label_block_kind_metcon)
    val row = compose.onNodeWithTag(editBlockTag(1, 3))
    assertButton(row, block, CoreR.string.block_sheet_open)
    assertTrue(row.fetchSemanticsNode().config[BlockSummary])
  }

  @Test
  fun `a stored merged id opens the kept exercise in the row and in the state`() {
    val viewModel = show(treadmillWorkout())

    val content = viewModel.state.value as HistoryDetailVmState.Content
    val technique = content.blocks.single().items.single().technique
    assertEquals(listOf(TREADMILL_STEP), technique.instructions)
    assertEquals(listOf(TREADMILL_IMAGE), technique.images)
    val swap = content.edits.single().changes.single() as EditChangeUi.ExerciseSwapped
    assertEquals(listOf(TREADMILL_STEP), swap.toTechnique.instructions)
    assertEquals(listOf(TREADMILL_IMAGE), swap.toTechnique.images)

    compose.onNodeWithTag("$HISTORY_EXERCISE_TAG:0:0").performScrollTo().performClick()
    compose.waitForIdle()
    assertTrue(TREADMILL_STEP in sheetTexts(), "${sheetTexts()}")
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `russian names announce the same open technique action`() {
    show(editedWorkout)

    val row = compose.onNodeWithTag(editNameTag(0, 0, EditNameSide.To))
    assertButton(row, "Push-up")
    assertTrue(
      row.fetchSemanticsNode().config[SemanticsActions.OnClick].label?.startsWith("Техника") ==
        true,
    )
  }

  private fun treadmillWorkout(): WorkoutRecord {
    val before = plan(strength(item("bench")))
    val after = plan(strength(item("Running_Treadmill")))
    return editedWorkout.copy(
      plan = after,
      edits =
        listOf(
          Edit(
            Instant.fromEpochMilliseconds(1_796_000_060_000L),
            EditSource.Manual,
            null,
            before,
            after,
          ),
        ),
    )
  }

  private fun show(record: WorkoutRecord): HistoryDetailViewModel {
    val viewModel =
      HistoryDetailViewModel(record.id, FakeWorkouts(listOf(record)), catalog, historyZone)
    compose.setContent { AppTheme { Surface { HistoryDetailRoute(viewModel, {}) } } }
    compose.waitForIdle()
    return viewModel
  }

  private fun open(tag: String) {
    compose.onNodeWithTag(tag).performScrollTo().performClick()
    compose.waitForIdle()
    compose.onNodeWithTag(TECHNIQUE_SCROLL_TAG).assertIsDisplayed()
  }

  /** A button with the block row's TalkBack action and at least a touch target tall. */
  private fun assertButton(
    node: SemanticsNodeInteraction,
    name: String,
    action: Int = CoreR.string.technique_open,
  ) {
    node.assert(hasClickAction())
    val semantics = node.fetchSemanticsNode()
    assertEquals(Role.Button, semantics.config[SemanticsProperties.Role])
    assertEquals(
      label(action, name),
      semantics.config[SemanticsActions.OnClick].label,
    )
    val minHeight = with(compose.density) { Sizes().touchTarget.toPx() }
    assertTrue(semantics.size.height >= minHeight, "$name is ${semantics.size.height} px tall")
  }

  private fun sheetTexts(): List<String> =
    compose
      .onNodeWithTag(TECHNIQUE_SCROLL_TAG)
      .fetchSemanticsNode()
      .children
      .flatMap { it.config.getOrElse(SemanticsProperties.Text) { emptyList() } }
      // Sheet text may carry zero-width break hints after hyphens; compare the visible words.
      .map { it.text.replace("\u200B", "").replace("\u00AD", "") }

  private fun label(resId: Int, vararg args: Any): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId, *args)
}
