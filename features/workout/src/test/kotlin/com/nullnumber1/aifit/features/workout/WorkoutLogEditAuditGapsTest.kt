package com.nullnumber1.aifit.features.workout

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.workout.edit.ItemEditSheetContent
import com.nullnumber1.aifit.features.workout.edit.ItemEditState
import com.nullnumber1.aifit.features.workout.edit.Stepper
import com.nullnumber1.aifit.features.workout.edit.StepperRow
import com.nullnumber1.aifit.features.workout.edit.TimerEditSheetContent
import com.nullnumber1.aifit.features.workout.edit.TimerEditState
import com.nullnumber1.aifit.features.workout.log.MetconInputMode
import com.nullnumber1.aifit.features.workout.log.MetconResultSheetContent
import com.nullnumber1.aifit.features.workout.log.MetconResultState
import com.nullnumber1.aifit.features.workout.log.SetEditSheetContent
import com.nullnumber1.aifit.features.workout.log.SetEditState
import com.nullnumber1.aifit.features.workout.log.SetLogTable
import com.nullnumber1.aifit.features.workout.log.SetRowUi
import java.util.Locale
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Node-bounds checks for the workout log and edit sheets UI audit of 11 December. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WorkoutLogEditAuditGapsTest {

  @get:Rule val compose = createComposeRule()

  // Item 1: set table columns keep their gap and the large Russian dose stays inside its column.
  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `item 1 English normal font set table`() = checkSetTable()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 1 English double font set table`() = checkSetTable()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `item 1 Russian normal font set table`() = checkSetTable()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 1 Russian double font set table`() = checkSetTable()

  // Item 2: steppers grow with their value, minus buttons align and labels keep their gap.
  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `item 2 English normal font stepper`() = checkStepper()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 2 English double font stepper`() = checkStepper()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `item 2 Russian normal font stepper`() = checkStepper()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 2 Russian double font stepper`() = checkStepper()

  // Item 3: a long exercise name never pushes the picker icon off screen.
  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `item 3 English normal font exercise name`() = checkExerciseName()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 3 English double font exercise name`() = checkExerciseName()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `item 3 Russian normal font exercise name`() = checkExerciseName()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 3 Russian double font exercise name`() = checkExerciseName()

  // Item 4: every tall sheet scrolls to its action at double font scale on a narrow screen.
  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h200dp-xxhdpi", fontScale = 2f)
  fun `item 4 narrow timer sheet scrolls to save`() =
    checkScrollable({ TimerContent() }, R.string.workout_edit_save)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h200dp-xxhdpi", fontScale = 2f)
  fun `item 4 narrow metcon sheet scrolls to save`() =
    checkScrollable({ MetconContent() }, R.string.log_save)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h120dp-xxhdpi", fontScale = 2f)
  fun `item 4 narrow set sheet scrolls to save`() =
    checkScrollable({ SetContent() }, R.string.log_save)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 4f)
  fun `item 4 timer button grows with its label`() {
    compose.setContent { AppTheme { Surface(Modifier.fillMaxSize()) { TimerContent() } } }
    val button = compose.onNode(actionButton(R.string.workout_edit_save))
    assertTrue(
      button.fetchSemanticsNode().size.height > px(AppTheme.sizes.primaryAction),
      "Save button clips its large label: ${button.fetchSemanticsNode().size.height}",
    )
    compose.waitForIdle()
    compose.assertNoMidWordLineBreaks(useUnmergedTree = true)
  }

  private fun checkSetTable() {
    compose.setContent {
      AppTheme { Surface(Modifier.fillMaxSize()) { SetLogTable(filledRows(), {}, {}) } }
    }
    val head =
      (0..3).map {
        compose.onNodeWithTag("set_log_head_$it", useUnmergedTree = true).fetchSemanticsNode()
      }
    val cells =
      (0..3).map {
        compose
          .onAllNodesWithTag("set_log_cell_$it", useUnmergedTree = true)[0]
          .fetchSemanticsNode()
      }
    for (index in 1..3) {
      assertHorizontalGap(head[index - 1].boundsInRoot, head[index].boundsInRoot, "header $index")
      assertHorizontalGap(cells[index - 1].boundsInRoot, cells[index].boundsInRoot, "row $index")
    }
    head.forEach { assertSameCenter(head[0], it, true, "header") }
    cells.forEach { assertSameCenter(cells[0], it, true, "row") }
    val dose = if (russian()) "5 раз" else "5 reps"
    val unit = if (russian()) "\u00A0раз" else "\u00A0reps"
    // The logged chip in the fact column, not the planned one: only it can reach the done column.
    val chip =
      compose
        .onAllNodes(
          hasContentDescription(dose) and hasAnyAncestor(hasTestTag("set_log_cell_2")),
          useUnmergedTree = true,
        )[0]
        .fetchSemanticsNode()
    assertTrue(
      chip.boundsInRoot.left >= cells[2].boundsInRoot.left - 1f &&
        chip.boundsInRoot.right <= cells[2].boundsInRoot.right + 1f,
      "$dose leaves the fact column: ${chip.boundsInRoot}, ${cells[2].boundsInRoot}",
    )
    assertTrue(
      chip.boundsInRoot.right <= cells[3].boundsInRoot.left - px(AppTheme.spacing.xs) + 1f,
      "$dose touches the done column: ${chip.boundsInRoot}, ${cells[3].boundsInRoot}",
    )
    val unitLayout = mutableListOf<TextLayoutResult>()
    val unitNode = compose.onAllNodesWithText(unit, useUnmergedTree = true)[0].fetchSemanticsNode()
    assertEquals(
      true,
      unitNode.config[SemanticsActions.GetTextLayoutResult].action?.invoke(unitLayout),
      "no text layout for $unit",
    )
    assertFalse(unitLayout.single().hasVisualOverflow, "$dose is clipped")
    compose.waitForIdle()
    compose.assertNoMidWordLineBreaks(useUnmergedTree = true)
  }

  private fun checkStepper() {
    compose.setContent {
      AppTheme {
        Surface(Modifier.fillMaxSize()) {
          Column {
            StepperRow(label(R.string.workout_edit_sets), "5", {}, {})
            StepperRow(label(R.string.workout_edit_reps), "102.5", {}, {})
            StepperRow(
              label(R.string.workout_edit_rest),
              secondsLabel(),
              {},
              {},
            )
            Stepper(
              "value",
              "8888\n8888\n8888",
              {},
              {},
              Modifier.testTag("tall_stepper"),
              placeholder = true,
            )
          }
        }
      }
    }
    val labels =
      listOf(R.string.workout_edit_sets, R.string.workout_edit_reps, R.string.workout_edit_rest)
        .map { label(it) }
    val minus = labels.map {
      compose
        .onNodeWithContentDescription(label(R.string.workout_edit_decrease, it))
        .fetchSemanticsNode()
    }
    assertSteppersAligned(labels, minus)
    assertStepperValues(minus[2].boundsInRoot.right)
    compose.waitForIdle()
    compose.assertNoMidWordLineBreaks(useUnmergedTree = true)
  }

  private fun assertSteppersAligned(labels: List<String>, minus: List<SemanticsNode>) {
    minus.forEach { assertSameCenter(minus[0], it, false, "minus button") }
    labels.forEachIndexed { index, name ->
      assertHorizontalGap(
        compose.onNodeWithText(name, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot,
        minus[index].boundsInRoot,
        "$name and its stepper",
        AppTheme.spacing.s,
      )
    }
  }

  private fun assertStepperValues(minusRight: Float) {
    val tall = compose.onNodeWithTag("tall_stepper").fetchSemanticsNode()
    assertTrue(
      tall.size.height > px(AppTheme.sizes.touchTarget),
      "stepper clips its large value: ${tall.size.height}",
    )
    val timed = secondsLabel()
    val number = timed.takeWhile { it.isDigit() }
    val unit = timed.drop(number.length).trim()
    val numberNode = compose.onNodeWithText(number, useUnmergedTree = true).fetchSemanticsNode()
    val unitNode = compose.onNodeWithText(unit, useUnmergedTree = true).fetchSemanticsNode()
    listOf(numberNode, unitNode).forEach { node ->
      assertTrue(
        node.boundsInRoot.left >= minusRight,
        "$timed overlaps the stepper buttons: ${node.boundsInRoot}, $minusRight",
      )
    }
    val layout = mutableListOf<TextLayoutResult>()
    assertEquals(
      true,
      unitNode.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layout),
      "no text layout for $unit",
    )
    assertFalse(layout.single().hasVisualOverflow, "$timed is clipped")
  }

  private fun checkExerciseName() {
    val name = if (russian()) LONG_RU_EXERCISE else LONG_EN_EXERCISE
    compose.setContent {
      AppTheme {
        Surface(Modifier.fillMaxSize()) {
          ItemEditSheetContent(auditItemState(name), {}, {}, {}, {})
        }
      }
    }
    val label =
      compose
        .onNodeWithTag("item_exercise_name", useUnmergedTree = true)
        .fetchSemanticsNode()
        .boundsInRoot
    val icon =
      compose
        .onNodeWithTag("item_exercise_icon", useUnmergedTree = true)
        .fetchSemanticsNode()
        .boundsInRoot
    val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
    assertHorizontalGap(label, icon, "exercise name and picker icon")
    assertTrue(icon.right <= root.right + 1f, "picker icon is outside the screen: $icon, $root")
    compose.waitForIdle()
    compose.assertNoMidWordLineBreaks(useUnmergedTree = true)
  }

  private fun checkScrollable(content: @Composable () -> Unit, action: Int) {
    compose.setContent { AppTheme { Surface(Modifier.fillMaxSize()) { content() } } }
    val viewport = compose.onRoot().fetchSemanticsNode().boundsInRoot
    val button = compose.onNode(actionButton(action))
    val before = button.fetchSemanticsNode().boundsInRoot
    assertTrue(
      before.height == 0f || before.top >= viewport.bottom - 1f,
      "action was already inside the viewport, so the scroll check is vacuous: $before, $viewport",
    )
    compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollBy)).performSemanticsAction(
      SemanticsActions.ScrollBy,
    ) {
      assertTrue(it.invoke(0f, 10_000f), "scroll action was rejected")
    }
    compose.waitForIdle()
    val after = button.fetchSemanticsNode().boundsInRoot
    assertTrue(after.height > 0f, "action never became visible after scrolling: $after")
    assertTrue(
      after.bottom <= viewport.bottom + 1f && after.top >= viewport.top - 1f,
      "action is outside the viewport after scrolling: $after, $viewport",
    )
    assertTrue(
      button.fetchSemanticsNode().size.height >= px(AppTheme.sizes.touchTarget) - 1f,
      "action is shorter than the touch target",
    )
    compose.assertNoMidWordLineBreaks(useUnmergedTree = true)
  }

  @Composable private fun TimerContent() = TimerEditSheetContent(auditTimerState(), {}, {})

  @Composable
  private fun MetconContent() =
    MetconResultSheetContent(
      MetconResultState(1, MetconInputMode.RoundsAndReps, 600, 5, 7, 485, false),
      {},
      {},
    )

  @Composable private fun SetContent() = SetEditSheetContent(SetEditState(102.5, 12), {}, {})

  private fun assertHorizontalGap(
    first: Rect,
    second: Rect,
    name: String,
    gap: Dp = AppTheme.spacing.xs,
  ) {
    assertFalse(first.overlaps(second), "$name overlap: $first, $second")
    val distance = if (first.right <= second.left) second.left - first.right else 0f
    assertTrue(distance >= px(gap) - 1f, "$name gap $distance is below $gap: $first, $second")
  }

  private fun assertSameCenter(
    first: SemanticsNode,
    second: SemanticsNode,
    vertical: Boolean,
    name: String,
  ) {
    val (a, b) =
      if (vertical) {
        first.boundsInRoot.top + first.boundsInRoot.bottom to
          second.boundsInRoot.top + second.boundsInRoot.bottom
      } else {
        first.boundsInRoot.left + first.boundsInRoot.right to
          second.boundsInRoot.left + second.boundsInRoot.right
      }
    assertTrue(abs((a - b) / 2f) < 1f, "$name is not aligned: $a, $b")
  }

  private fun filledRows() =
    listOf(
      SetRowUi(
        0,
        0,
        if (russian()) "Приседания со штангой" else "Back squat",
        60.0,
        5,
        60.0,
        5,
        true,
      ),
      SetRowUi(
        0,
        1,
        if (russian()) "Приседания со штангой" else "Back squat",
        60.0,
        5,
        62.5,
        5,
        true,
      ),
      SetRowUi(
        1,
        0,
        if (russian()) "Отжимания на брусьях" else "Parallel bar dip",
        null,
        12,
        null,
        12,
        true,
      ),
    )

  private fun actionButton(id: Int) =
    hasText(label(id)) and
      SemanticsMatcher.expectValue(
        SemanticsProperties.Role,
        androidx.compose.ui.semantics.Role.Button,
      )

  private fun px(dp: Dp): Float = with(compose.density) { dp.toPx() }

  private fun russian(): Boolean = Locale.getDefault().language == "ru"

  private fun label(id: Int, vararg args: Any): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id, *args)

  private fun secondsLabel(): String =
    ApplicationProvider.getApplicationContext<Context>()
      .resources
      .getQuantityString(R.plurals.workout_edit_seconds, 120, 120)

  internal companion object {
    const val LONG_RU_EXERCISE = "Сгибания рук со штангой в положении лёжа на наклонной скамье"
    const val LONG_EN_EXERCISE = "Incline bench barbell biceps curl with a narrow grip"
  }
}

internal fun auditTimerState() =
  TimerEditState(
    BlockFormat.Intervals,
    TimerSpec(
      durationSec = null,
      timeCapSec = null,
      intervalSec = null,
      workSec = 45,
      restSec = 90,
      rounds = 12,
    ),
  )

internal fun auditItemState(name: String) =
  ItemEditState(
    exerciseId = "curl",
    exerciseName = name,
    pattern = MovementPattern.Squat,
    sets = 4,
    reps = 8,
    kg = 60.0,
    calories = null,
    distanceM = null,
    timeSec = null,
    restSec = 90,
    original =
      Item(
        exerciseId = "curl",
        newExercise = null,
        sets = 4,
        reps = 8,
        timeSec = null,
        distanceM = null,
        calories = null,
        load = Load(60.0, null, null),
        restSec = 90,
        note = null,
      ),
  )

/** Russian references for the log and edit surfaces of the 11 December UI audit. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class WorkoutAuditRussianScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun setTableRu() =
    capture("audit_set_table_ru_light", guardThemes = false) { SetLogTable(longRows(), {}, {}) }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun setTableRuLargeFont() =
    capture("audit_set_table_ru_large_font_light", guardThemes = false) {
      SetLogTable(longRows(), {}, {})
    }

  @Test
  fun itemSheetRu() =
    capture("audit_item_edit_ru_light") { ItemEditSheetContent(longItem(), {}, {}, {}, {}) }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun itemSheetRuLargeFont() =
    capture("audit_item_edit_ru_large_font_light") {
      ItemEditSheetContent(longItem(), {}, {}, {}, {})
    }

  @Test
  fun timerSheetRu() =
    capture("audit_timer_edit_ru_light") { TimerEditSheetContent(timer(), {}, {}) }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun timerSheetRuLargeFont() =
    capture("audit_timer_edit_ru_large_font_light") {
      TimerEditSheetContent(timer(), {}, {})
    }

  @Test fun metconSheetRu() = capture("audit_metcon_ru_light") { MetconContent() }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun metconSheetRuLargeFont() = capture("audit_metcon_ru_large_font_light") { MetconContent() }

  @Test
  fun setSheetRu() =
    capture("audit_set_edit_ru_light") { SetEditSheetContent(SetEditState(102.5, 12), {}, {}) }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun setSheetRuLargeFont() =
    capture("audit_set_edit_ru_large_font_light") {
      SetEditSheetContent(SetEditState(102.5, 12), {}, {})
    }

  @Composable
  private fun MetconContent() =
    MetconResultSheetContent(
      MetconResultState(1, MetconInputMode.RoundsAndReps, 600, 12, 24, 485, false),
      {},
      {},
    )

  private fun capture(
    name: String,
    guardThemes: Boolean = true,
    content: @Composable () -> Unit,
  ) {
    val settings = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))
    compose.setContent {
      AppTheme(settings.value) {
        Surface(Modifier.fillMaxSize()) { content() }
      }
    }
    compose.waitForIdle()
    compose.assertNoMidWordLineBreaks(useUnmergedTree = true)
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    if (guardThemes) compose.assertContrastGuardAcrossThemes(settings)
  }

  private fun longRows() =
    listOf(
      SetRowUi(0, 0, "Приседания со штангой на грудь", 102.5, 12, 102.5, 12, true),
      SetRowUi(0, 1, "Приседания со штангой на грудь", 102.5, 12, 105.0, 12, true),
      SetRowUi(1, 0, "Отжимания на параллельных брусьях", null, 15, null, 15, true),
      SetRowUi(1, 1, "Отжимания на параллельных брусьях", null, 15, null, null, false),
    )

  private fun longItem() =
    auditItemState(WorkoutLogEditAuditGapsTest.LONG_RU_EXERCISE)
      .copy(sets = 5, reps = 12, kg = 102.5, restSec = 120)

  private fun timer() = auditTimerState()
}
