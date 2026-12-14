package com.nullnumber1.aifit.features.workout.edit

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.ui.R as UiR
import com.nullnumber1.aifit.core.ui.label.formatNumber
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.onMergedText
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class EditSheetsScreenshotTest {
  @get:Rule val compose = createComposeRule()

  @Test fun itemContentLight() = captureItem(ThemeMode.Light, "edit_item_content_light")

  @Test fun itemContentDark() = captureItem(ThemeMode.Dark, "edit_item_content_dark")

  @Test
  fun itemCardioLight() = captureItem(ThemeMode.Light, "edit_item_cardio_light", cardioState())

  @Test fun itemCarryLight() = captureItem(ThemeMode.Light, "edit_item_carry_light", carryState())

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun itemCardioLargeFontLight() =
    captureItem(ThemeMode.Light, "edit_item_cardio_large_font_light", cardioState())

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun itemCarryLargeFontLight() =
    captureItem(ThemeMode.Light, "edit_item_carry_large_font_light", carryState())

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun itemRuLight() = captureItem(ThemeMode.Light, "edit_item_ru_light", cardioState())

  /** The Russian edit sheet calls a plan item an exercise, not a position. */
  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `ru item sheet title names an exercise`() {
    compose.setContent {
      AppTheme { Surface { ItemEditSheetContent(cardioState(), {}, {}, {}, {}) } }
    }
    compose.onNodeWithText("Изменить упражнение").assertIsDisplayed()
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `ru large font keeps the stepper inside the screen`() {
    val settings = mutableStateOf(ThemeSettings())
    compose.setContent {
      AppTheme(settings.value) { Surface { ItemEditSheetContent(cardioState(), {}, {}, {}, {}) } }
    }
    val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
    val amount = compose.onNodeWithText("12", substring = true).fetchSemanticsNode().boundsInRoot
    val more =
      compose
        .onNodeWithContentDescription(increase(R.string.workout_edit_calories))
        .fetchSemanticsNode()
        .boundsInRoot
    assertTrue(amount.right <= more.left)
    listOf(amount, more).forEach { bounds ->
      assertTrue(bounds.left >= root.left && bounds.right <= root.right)
      assertTrue(bounds.top >= root.top && bounds.bottom <= root.bottom)
    }
    listOf(
        R.string.workout_edit_calories,
        R.string.workout_edit_distance,
        R.string.workout_edit_time,
        R.string.workout_edit_rest,
        R.string.workout_edit_delete,
        R.string.workout_edit_save,
      )
      .forEach { id ->
        assertFitsOnOneLine(
          textLayout(compose.onNodeWithText(label(id), useUnmergedTree = true)),
          label(id),
        )
      }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/edit_item_ru_large_font_light.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }

  @Test fun timerContentLight() = captureTimer(ThemeMode.Light, "edit_timer_content_light")

  @Test fun timerContentDark() = captureTimer(ThemeMode.Dark, "edit_timer_content_dark")

  @Test fun pickerContentLight() = capturePicker(ThemeMode.Light, "edit_picker_content_light")

  @Test fun pickerContentDark() = capturePicker(ThemeMode.Dark, "edit_picker_content_dark")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun pickerLargeFontLight() = capturePicker(ThemeMode.Light, "edit_picker_large_font_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun pickerRuLight() = capturePicker(ThemeMode.Light, "edit_picker_ru_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun pickerRuLargeFontLight() = capturePicker(ThemeMode.Light, "edit_picker_ru_large_font_light")

  @Test
  fun `item sheet mounts its content`() {
    compose.setContent { AppTheme { ItemEditSheet(itemState(), {}, {}, {}, {}, {}) } }
    compose.onNodeWithText(label(R.string.workout_edit_item_title)).assertExists()
  }

  @Test
  fun `cardio item shows calories and distance but no weight sets or reps`() {
    val events = mutableListOf<ItemEditEvent>()
    compose.setContent {
      AppTheme { Surface { ItemEditSheetContent(cardioState(), { events.add(it) }, {}, {}, {}) } }
    }
    compose.onMergedText("12 cal").assertIsDisplayed()
    compose.onNodeWithContentDescription(increase(R.string.workout_edit_calories)).performClick()
    assertEquals(listOf<ItemEditEvent>(ItemEditEvent.CaloriesDelta(1)), events)
    compose.onNodeWithText(label(R.string.workout_edit_distance)).assertIsDisplayed()
    compose.onAllNodesWithText(label(R.string.workout_edit_unset)).assertCountEquals(3)
    for (id in
      listOf(R.string.workout_edit_kg, R.string.workout_edit_sets, R.string.workout_edit_reps)) {
      compose.onAllNodesWithText(label(id)).assertCountEquals(0)
    }
  }

  @Test
  fun `carry item shows distance and weight and steps by ten meters`() {
    val events = mutableListOf<ItemEditEvent>()
    compose.setContent {
      AppTheme { Surface { ItemEditSheetContent(carryState(), { events.add(it) }, {}, {}, {}) } }
    }
    compose.onMergedText("40 m").assertIsDisplayed()
    compose.onNodeWithText(label(R.string.workout_edit_kg)).assertIsDisplayed()
    compose.onNodeWithText("32").assertIsDisplayed()
    compose.onNodeWithText(label(R.string.workout_edit_sets)).assertIsDisplayed()
    compose.onNodeWithContentDescription(increase(R.string.workout_edit_distance)).performClick()
    assertEquals(listOf<ItemEditEvent>(ItemEditEvent.DistanceDelta(DISTANCE_STEP_M)), events)
  }

  @Test
  fun `an invalid weight no longer blocks saving after the field is hidden`() {
    val base = itemState()
    var draft by
      mutableStateOf(
        base.copy(kg = null, original = base.original.copy(load = Load(null, 6.0, null))),
      )
    compose.setContent {
      AppTheme {
        Surface {
          ItemEditSheetContent(draft, { draft = ItemEditReducer.reduce(draft, it) }, {}, {}, {})
        }
      }
    }
    compose.onNode(hasSetTextAction()).performTextReplacement("401")
    compose
      .onNodeWithText(
        label(R.string.workout_edit_kg_error, formatNumber(editLimits.maxKg, Locale.getDefault())),
      )
      .assertIsDisplayed()
    compose.onNodeWithText(label(R.string.workout_edit_save)).assertIsNotEnabled()

    compose.runOnIdle {
      draft =
        ItemEditReducer.reduce(
          draft,
          ItemEditEvent.Exercise(
            ExerciseOption("row-1", "Row for calories", MovementPattern.Cardio),
          ),
        )
    }
    compose.onAllNodesWithText(label(R.string.workout_edit_kg)).assertCountEquals(0)
    compose
      .onAllNodesWithText(
        label(R.string.workout_edit_kg_error, formatNumber(editLimits.maxKg, Locale.getDefault())),
      )
      .assertCountEquals(0)
    compose.onNodeWithText(label(R.string.workout_edit_save)).assertIsEnabled()
  }

  @Test
  fun `timer sheet shows the title and the format as separate nodes without markup`() {
    compose.setContent { AppTheme { TimerEditSheet(timerState(), {}, {}, {}) } }
    compose.onNodeWithText(label(R.string.workout_edit_timer)).assertIsDisplayed()
    compose.onNodeWithText(label(UiR.string.label_block_format_emom)).assertIsDisplayed()
    compose.onAllNodes(hasText("·", substring = true)).assertCountEquals(0)
  }

  @Test
  fun `picker sheet mounts its content`() {
    compose.setContent { AppTheme { ExercisePickerSheet(options(), "", {}, {}, {}) } }
    compose.onNodeWithText(label(R.string.workout_edit_picker_title)).assertExists()
  }

  @Test
  fun `stepper buttons announce their field and send events`() {
    val itemEvents = mutableListOf<ItemEditEvent>()
    val timerEvents = mutableListOf<TimerEditEvent>()
    compose.setContent {
      AppTheme {
        Surface {
          Column {
            ItemEditSheetContent(itemState(), { itemEvents.add(it) }, {}, {}, {})
            TimerEditSheetContent(timerState(), { timerEvents.add(it) }, {})
          }
        }
      }
    }
    compose
      .onNodeWithContentDescription(
        label(R.string.workout_edit_increase, label(R.string.workout_edit_sets)),
      )
      .assertIsDisplayed()
      .performClick()
    compose
      .onNodeWithContentDescription(
        label(R.string.workout_edit_decrease, label(R.string.workout_edit_sets)),
      )
      .assertIsDisplayed()
      .performClick()
    assertEquals(
      listOf<ItemEditEvent>(ItemEditEvent.SetsDelta(1), ItemEditEvent.SetsDelta(-1)),
      itemEvents,
    )
    compose
      .onNodeWithContentDescription(
        label(R.string.workout_edit_increase, label(R.string.workout_edit_rounds)),
      )
      .assertIsDisplayed()
      .performClick()
    assertEquals(listOf<TimerEditEvent>(TimerEditEvent.Field(TimerField.Rounds, 1)), timerEvents)
  }

  @Test
  fun `unset values read as a muted word and steppers show no symbol text`() {
    var variant = Color.Unspecified
    compose.setContent {
      AppTheme {
        variant = MaterialTheme.colorScheme.onSurfaceVariant
        Surface {
          Column {
            ItemEditSheetContent(itemState(), {}, {}, {}, {})
            TimerEditSheetContent(
              TimerEditState(
                BlockFormat.Amrap,
                TimerSpec(
                  durationSec = null,
                  timeCapSec = null,
                  intervalSec = null,
                  workSec = null,
                  restSec = null,
                  rounds = 5,
                ),
              ),
              {},
              {},
            )
          }
        }
      }
    }
    compose.onAllNodesWithText("Not set").assertCountEquals(2)
    val results = mutableListOf<TextLayoutResult>()
    val laidOut =
      compose
        .onAllNodesWithText("Not set")[0]
        .fetchSemanticsNode()
        .config[SemanticsActions.GetTextLayoutResult]
        .action
        ?.invoke(results)
    assertEquals(true, laidOut)
    assertEquals(variant, results.single().layoutInput.style.color)
    compose.onAllNodes(hasText("−", substring = true)).assertCountEquals(0)
    compose.onAllNodes(hasText("+", substring = true)).assertCountEquals(0)
    compose.onAllNodes(hasText("—", substring = true)).assertCountEquals(0)
  }

  @Test
  fun `invalid weight shows an error and blocks save`() {
    var saves = 0
    compose.setContent {
      AppTheme {
        Surface { ItemEditSheetContent(itemState(), {}, {}, { saves++ }, {}) }
      }
    }
    compose.onNodeWithText(label(R.string.workout_edit_kg)).assertExists()
    compose.onNodeWithText("60").performTextReplacement("401")
    compose
      .onNodeWithText(
        label(R.string.workout_edit_kg_error, formatNumber(editLimits.maxKg, Locale.getDefault())),
      )
      .assertIsDisplayed()
    compose.onNodeWithText(label(R.string.workout_edit_save)).assertIsNotEnabled()
    assertEquals(0, saves)
    compose.onNodeWithText("401").performTextReplacement("62,5")
    assertEquals(
      0,
      compose
        .onAllNodesWithText(
          label(
            R.string.workout_edit_kg_error,
            formatNumber(editLimits.maxKg, Locale.getDefault()),
          ),
        )
        .fetchSemanticsNodes()
        .size,
    )
    compose.onNodeWithText(label(R.string.workout_edit_save)).assertIsEnabled().performClick()
    assertEquals(1, saves)
  }

  @Test
  fun `a valid plan weight above 300 kg does not block saving`() {
    compose.setContent {
      AppTheme {
        Surface {
          ItemEditSheetContent(itemState().copy(kg = 350.0), {}, {}, {}, {})
        }
      }
    }
    assertEquals(
      0,
      compose
        .onAllNodesWithText(
          label(
            R.string.workout_edit_kg_error,
            formatNumber(editLimits.maxKg, Locale.getDefault()),
          ),
        )
        .fetchSemanticsNodes()
        .size,
    )
    compose.onNodeWithText(label(R.string.workout_edit_save)).assertIsEnabled()
  }

  private fun captureItem(mode: ThemeMode, name: String, state: ItemEditState = itemState()) {
    val settings = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent {
      AppTheme(settings.value) {
        Surface { ItemEditSheetContent(state, {}, {}, {}, {}) }
      }
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }

  private fun captureTimer(mode: ThemeMode, name: String) {
    val settings = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent {
      AppTheme(settings.value) {
        Surface { TimerEditSheetContent(timerState(), {}, {}) }
      }
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }

  private fun capturePicker(mode: ThemeMode, name: String) {
    val settings = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent {
      AppTheme(settings.value) {
        Surface { ExercisePickerSheetContent(options(), "", {}, {}) }
      }
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }

  private fun itemState() =
    ItemEditState(
      exerciseId = "back-squat",
      exerciseName = "Back squat",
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
          exerciseId = "back-squat",
          newExercise = null,
          sets = 4,
          reps = 8,
          timeSec = null,
          distanceM = null,
          calories = null,
          load = Load(kg = 60.0, rpe = null, percent1rm = null),
          restSec = 90,
          note = null,
        ),
    )

  private fun cardioState() =
    ItemEditState(
      exerciseId = "air_bike_calories",
      exerciseName = "Air bike",
      pattern = MovementPattern.Cardio,
      sets = null,
      reps = null,
      kg = null,
      calories = 12,
      distanceM = null,
      timeSec = null,
      restSec = null,
      original =
        Item(
          exerciseId = "air_bike_calories",
          newExercise = null,
          sets = null,
          reps = null,
          timeSec = null,
          distanceM = null,
          calories = 12,
          load = Load(kg = null, rpe = 6.0, percent1rm = null),
          restSec = null,
          note = null,
        ),
    )

  private fun carryState() =
    ItemEditState(
      exerciseId = "farmer_carry",
      exerciseName = "Farmer carry",
      pattern = MovementPattern.Carry,
      sets = 3,
      reps = null,
      kg = 32.0,
      calories = null,
      distanceM = 40,
      timeSec = null,
      restSec = 60,
      original =
        Item(
          exerciseId = "farmer_carry",
          newExercise = null,
          sets = 3,
          reps = null,
          timeSec = null,
          distanceM = 40,
          calories = null,
          load = Load(kg = 32.0, rpe = null, percent1rm = null),
          restSec = 60,
          note = null,
        ),
    )

  private fun timerState() =
    TimerEditState(
      BlockFormat.Emom,
      TimerSpec(
        durationSec = null,
        timeCapSec = null,
        intervalSec = 60,
        workSec = null,
        restSec = null,
        rounds = 12,
      ),
    )

  private fun options() =
    listOf(
      ExerciseOption("back-squat", "Back squat", MovementPattern.Squat),
      ExerciseOption("deadlift", "Romanian deadlift", MovementPattern.Hinge),
      ExerciseOption("bench", "Bench press", MovementPattern.PushHorizontal),
      ExerciseOption("pull-up", "Pull-up", MovementPattern.PullVertical),
    )

  /**
   * The whole label fits its laid-out width on one line. `hasVisualOverflow` is not used: inside a
   * weighted button it reports a width overflow for a label narrower than its constraint.
   */
  private fun assertFitsOnOneLine(layout: TextLayoutResult, text: String) {
    assertEquals(1, layout.lineCount, "label=$text")
    assertFalse(layout.didOverflowHeight, "label=$text")
    assertTrue(
      layout.multiParagraph.intrinsics.maxIntrinsicWidth <= layout.size.width + 0.5f,
      "label=$text width=${layout.multiParagraph.intrinsics.maxIntrinsicWidth} in ${layout.size}",
    )
  }

  private fun textLayout(node: SemanticsNodeInteraction): TextLayoutResult {
    val results = mutableListOf<TextLayoutResult>()
    val laidOut =
      node.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
    assertEquals(true, laidOut)
    return results.single()
  }

  private fun increase(id: Int): String = label(R.string.workout_edit_increase, label(id))

  private fun label(id: Int, vararg args: Any): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id, *args)
}
