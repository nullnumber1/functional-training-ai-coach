package com.nullnumber1.aifit.features.workout.acceptance

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.findViewTreeOnBackPressedDispatcherOwner
import androidx.compose.material3.Surface
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.core.graphics.get
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.preview.vm.WorkoutPreviewRoute
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/** The whole plan fits, so no row is under the fade of the scroll. */
private const val WHOLE_PLAN = "w411dp-h1600dp-xhdpi"

/** A `ShapedIcon` is 40 dp wide; the scallops of its shape may take a few off. */
private const val ANCHOR_DP = 34

/** A difference this large is a drawing, not the dither of a background. */
private const val ANCHOR_DELTA = 8

/** Acceptance tests of #696, part 2: the "Add exercise" row of the preview. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-$WHOLE_PLAN")
class AddExerciseRowAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val context: Context = ApplicationProvider.getApplicationContext()
  private val workouts = ChangingPlan(PreviewVmFixtures.record)
  private val blocks = PreviewVmFixtures.record.plan.blocks.indices

  @Test
  fun `the row has a shaped anchor in every block`() {
    show()

    blocks.forEach { assertAnchor(it) }
  }

  @Test
  @Config(qualifiers = "ru-$WHOLE_PLAN")
  fun `the row has a shaped anchor in Russian`() {
    show()

    blocks.forEach { assertAnchor(it) }
  }

  @Test
  fun `the row is still described with the number of its block`() {
    show()

    listOf("Add exercise to block 1", "Add exercise to block 2", "Add exercise to block 3")
      .forEach { compose.onNodeWithContentDescription(it).assertIsDisplayed() }
  }

  @Test
  fun `the row of a locked block opens nothing`() {
    workouts.record.value = locked(block = 0)
    show()

    row(0).assertHasNoClickAction().performTouchInput { click() }
    compose.waitForIdle()

    assertPickers(0)
    row(1).assertHasClickAction()
  }

  @Test
  fun `the row keeps its place and anchor after Back from the picker`() {
    show()
    val before = bounds(row(1))
    assertAnchor(1)

    row(1).performClick()
    compose.waitForIdle()
    assertPickers(1)
    pressBack()

    assertPickers(0)
    assertEquals(before, bounds(row(1)))
    assertAnchor(1)
  }

  @Test
  fun `two taps on the row open one picker`() {
    show()
    val tap = checkNotNull(row(1).fetchSemanticsNode().config[SemanticsActions.OnClick].action)

    compose.runOnUiThread { listOf(tap(), tap()) }
    compose.waitForIdle()

    assertPickers(1)
    pressBack()
    assertPickers(0)
  }

  @Test
  fun `the row stops opening the picker when its block becomes locked`() {
    show()
    row(0).assertHasClickAction()

    compose.runOnIdle { workouts.record.value = locked(block = 0) }
    compose.waitForIdle()

    row(0).assertHasNoClickAction().performTouchInput { click() }
    compose.waitForIdle()
    assertPickers(0)
  }

  private fun locked(block: Int): WorkoutRecord =
    PreviewVmFixtures.record.copy(completedBlocks = setOf(block))

  private fun show() {
    val viewModel = PreviewVmFixtures.viewModel(workouts = workouts)
    compose.setContent {
      AppTheme { Surface { WorkoutPreviewRoute(viewModel, onBack = {}, onOpenRun = {}) } }
    }
    compose.waitForIdle()
  }

  private fun description(block: Int): String =
    context.getString(R.string.preview_add_exercise_description, block + 1)

  private fun row(block: Int): SemanticsNodeInteraction =
    compose.onNodeWithContentDescription(description(block)).assertIsDisplayed()

  private fun bounds(node: SemanticsNodeInteraction): Rect = node.fetchSemanticsNode().boundsInRoot

  private fun assertPickers(count: Int) {
    compose
      .onAllNodesWithText(context.getString(R.string.workout_edit_picker_title))
      .assertCountEquals(count)
  }

  /** The anchor is decorative, so it is measured in the pixels between the row start and label. */
  private fun assertAnchor(block: Int) {
    val row = bounds(row(block))
    val label =
      bounds(
        compose.onNode(
          hasText(context.getString(R.string.preview_add_exercise)) and
            hasAnyAncestor(hasContentDescription(description(block))),
          useUnmergedTree = true,
        ),
      )
    val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
    val middle = row.center.y.roundToInt()
    val last = label.left.roundToInt() - px(2)
    val columns = (row.left.roundToInt() + px(2))..last
    val rows = (middle - px(8))..(middle + px(8))
    val drawn = bitmap.anchorWidth(columns, rows, background = bitmap[last, middle])
    assertTrue(
      drawn >= px(ANCHOR_DP),
      "block ${block + 1}: the icon is $drawn px wide, an anchor at least ${px(ANCHOR_DP)} px",
    )
  }

  private fun Bitmap.anchorWidth(columns: IntRange, rows: IntRange, background: Int): Int {
    val drawn = columns.filter { x ->
      rows.any { y -> delta(this[x, y], background) > ANCHOR_DELTA }
    }
    return if (drawn.isEmpty()) 0 else drawn.last() - drawn.first() + 1
  }

  private fun delta(first: Int, second: Int): Int =
    listOf(16, 8, 0).maxOf { shift ->
      abs((first shr shift and 0xFF) - (second shr shift and 0xFF))
    }

  private fun px(dp: Int): Int = with(compose.density) { dp.dp.roundToPx() }

  private fun pressBack() {
    val dialog = checkNotNull(ShadowDialog.getLatestDialog()) { "setup: the picker is not shown" }
    val owner =
      checkNotNull(dialog.window?.decorView?.findViewTreeOnBackPressedDispatcherOwner()) {
        "setup: the picker has no back dispatcher"
      }
    compose.runOnUiThread { owner.onBackPressedDispatcher.onBackPressed() }
    compose.waitForIdle()
  }
}

/** The synthetic workout of the preview; a test can change it while the screen is open. */
private class ChangingPlan(initial: WorkoutRecord) :
  WorkoutRepository by PreviewVmFixtures.workouts {
  val record = MutableStateFlow<WorkoutRecord?>(initial)

  override fun observe(id: String): Flow<WorkoutRecord?> = record

  override suspend fun get(id: String): WorkoutRecord? = record.value
}
