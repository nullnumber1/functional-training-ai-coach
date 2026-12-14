package com.nullnumber1.aifit.features.workout.log

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.workout.R
import java.util.Locale
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class LogScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun setTableLight() =
    capture("log_set_table_light", ThemeMode.Light) {
      SetLogTable(sampleRows(), onTap = {}, onLongPress = {})
    }

  @Test
  fun setTableDark() =
    capture("log_set_table_dark", ThemeMode.Dark) {
      SetLogTable(sampleRows(), onTap = {}, onLongPress = {})
    }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun setTableLargeFontLight() =
    capture("log_set_table_large_font_light", ThemeMode.Light) {
      SetLogTable(sampleRows(), onTap = {}, onLongPress = {})
    }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun setTableLargeFontDark() =
    capture("log_set_table_large_font_dark", ThemeMode.Dark) {
      SetLogTable(sampleRows(), onTap = {}, onLongPress = {})
    }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun setTableRuLight() =
    capture("log_set_table_ru_light", ThemeMode.Light) {
      SetLogTable(sampleRows(), onTap = {}, onLongPress = {})
    }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun setTableRussianDark() =
    capture("log_set_table_ru_dark", ThemeMode.Dark) {
      SetLogTable(russianRows(), onTap = {}, onLongPress = {})
    }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun setTableRussianLargeFontDark() =
    capture("log_set_table_ru_large_font_dark", ThemeMode.Dark) {
      SetLogTable(russianRows(), onTap = {}, onLongPress = {})
    }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `ru no data stays on one line inside its column`() {
    compose.setContent {
      AppTheme {
        Surface {
          SetLogTable(
            listOf(
              SetRowUi(0, 0, "Приседания со штангой", null, null, null, null, false),
              SetRowUi(1, 0, "Отжимания на параллельных брусьях", 60.0, 5, 60.0, 5, true),
              SetRowUi(1, 1, "Отжимания на параллельных брусьях", 60.0, 5, 62.5, 5, false),
            ),
            onTap = {},
            onLongPress = {},
          )
        }
      }
    }
    val placeholders = compose.onAllNodesWithText("Нет", useUnmergedTree = true)
    placeholders.assertCountEquals(2)
    val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
    val bounds = placeholders.fetchSemanticsNodes().map { it.boundsInRoot }
    assertTrue(bounds[0].right <= bounds[1].left)
    bounds.forEach { placeholder ->
      assertTrue(placeholder.left >= root.left && placeholder.right <= root.right)
      assertTrue(placeholder.top >= root.top && placeholder.bottom <= root.bottom)
    }
    placeholders.fetchSemanticsNodes().forEach { node ->
      val results = mutableListOf<TextLayoutResult>()
      val laidOut = node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
      assertEquals(true, laidOut)
      assertFalse(results.single().hasVisualOverflow)
      assertEquals(1, results.single().lineCount)
    }
    compose.waitForIdle()
    compose.assertNoMidWordLineBreaks(useUnmergedTree = true)
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/log_set_table_ru_large_font_light.png")
  }

  @Test
  fun `a mixed table keeps the neutral column heading`() {
    compose.setContent { AppTheme { SetLogTable(mixedRows(), onTap = {}, onLongPress = {}) } }

    compose.onNodeWithText(label(R.string.log_column_set)).assertIsDisplayed()
    compose.onNodeWithText(label(R.string.log_column_round)).assertDoesNotExist()
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `a mixed table keeps the neutral column heading in russian`() {
    compose.setContent { AppTheme { SetLogTable(mixedRows(), onTap = {}, onLongPress = {}) } }

    compose.onNodeWithText(label(R.string.log_column_set)).assertIsDisplayed()
    compose.onNodeWithText(label(R.string.log_column_round)).assertDoesNotExist()
  }

  @Test
  fun `an all-run table keeps the run column heading`() {
    compose.setContent {
      AppTheme { SetLogTable(allRunRows(), onTap = {}, onLongPress = {}) }
    }

    compose.onNodeWithText(label(R.string.log_column_round)).assertIsDisplayed()
    compose.onNodeWithText(label(R.string.log_column_set)).assertDoesNotExist()
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `an all-run table keeps the run column heading in russian at double font scale`() {
    compose.setContent {
      AppTheme { SetLogTable(allRunRows(), onTap = {}, onLongPress = {}) }
    }

    compose.onNodeWithText(label(R.string.log_column_round)).assertIsDisplayed()
    compose.onNodeWithText(label(R.string.log_column_set)).assertDoesNotExist()
    compose.waitForIdle()
    compose.assertNoMidWordLineBreaks(useUnmergedTree = true)
    compose.assertScreenLayout()
    compose.assertContrastGuard()
  }

  @Test
  fun `a jump row in a mixed table shows its planned reps`() {
    compose.setContent { AppTheme { SetLogTable(mixedRows(), onTap = {}, onLongPress = {}) } }

    compose.onNodeWithContentDescription("8 reps", useUnmergedTree = true).assertIsDisplayed()
    compose.onNodeWithText(label(R.string.log_column_set)).assertIsDisplayed()
  }

  @Test
  fun `set table labels weight and reps with unit words`() {
    compose.setContent { AppTheme { SetLogTable(sampleRows(), onTap = {}, onLongPress = {}) } }

    compose.onAllNodesWithContentDescription("60 kg", useUnmergedTree = true).assertCountEquals(4)
    compose.onAllNodesWithContentDescription("5 reps", useUnmergedTree = true).assertCountEquals(5)
    compose.onAllNodesWithContentDescription("12 reps", useUnmergedTree = true).assertCountEquals(4)
    compose.onAllNodesWithText("×", substring = true).assertCountEquals(0)
    compose.onAllNodesWithText("—", substring = true).assertCountEquals(0)
    compose.onAllNodesWithText("No data", useUnmergedTree = true).assertCountEquals(3)
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `no data stays on one line inside its column at double font scale`() {
    var variant = Color.Unspecified
    compose.setContent {
      AppTheme {
        variant = MaterialTheme.colorScheme.onSurfaceVariant
        Surface {
          SetLogTable(
            listOf(SetRowUi(0, 0, "Back squat", null, null, null, null, false)),
            onTap = {},
            onLongPress = {},
          )
        }
      }
    }
    val placeholders = compose.onAllNodesWithText("No data", useUnmergedTree = true)
    placeholders.assertCountEquals(2)
    placeholders.fetchSemanticsNodes().forEach { node ->
      val results = mutableListOf<TextLayoutResult>()
      val laidOut = node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
      assertEquals(true, laidOut)
      assertEquals(1, results.single().lineCount)
      assertEquals(variant, results.single().layoutInput.style.color)
    }
    val bounds = placeholders.fetchSemanticsNodes().map { it.boundsInRoot }
    assertTrue(bounds[0].right <= bounds[1].left)
    compose.waitForIdle()
    compose.assertNoMidWordLineBreaks(useUnmergedTree = true)
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `ru font scale two keeps decimals and units attached in log chips`() {
    compose.setContent {
      AppTheme {
        Surface {
          SetLogTable(
            listOf(
              SetRowUi(
                itemIndex = 0,
                setIndex = 0,
                exerciseName = "Бег по пересечённой местности",
                plannedKg = null,
                plannedReps = null,
                loggedKg = null,
                loggedReps = null,
                done = true,
                isRun = true,
                plannedDistanceM = 21_100.0,
                plannedTimeSec = 5_377,
                loggedDistanceM = 21_100.0,
                loggedTimeSec = 5_377,
              ),
              SetRowUi(0, 1, "Приседания со штангой", 62.5, 5, 62.5, 5, true),
            ),
            onTap = {},
            onLongPress = {},
          )
        }
      }
    }
    compose.waitForIdle()
    compose.assertNoMidWordLineBreaks(useUnmergedTree = true)
    compose.onAllNodesWithText("Бег", useUnmergedTree = true).assertCountEquals(0)
    compose
      .onAllNodesWithText("62.5", substring = true, useUnmergedTree = true)
      .assertCountEquals(0)
    compose
      .onAllNodesWithText("62,5\u00A0кг", substring = true, useUnmergedTree = true)
      .assertCountEquals(1)
    compose
      .onAllNodesWithText("29\u00A0мин", substring = true, useUnmergedTree = true)
      .assertCountEquals(1)
    compose
      .onNodeWithContentDescription("4 мин 14 с на км", useUnmergedTree = true)
      .assertIsDisplayed()
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `configuration locale formats log numbers when the process default is English`() {
    val previous = Locale.getDefault()
    Locale.setDefault(Locale.US)
    try {
      compose.setContent {
        AppTheme { Surface { SetLogTable(russianRows(), onTap = {}, onLongPress = {}) } }
      }
      compose.waitForIdle()
      compose.assertNoMidWordLineBreaks(useUnmergedTree = true)
      compose
        .onAllNodesWithText("62.5", substring = true, useUnmergedTree = true)
        .assertCountEquals(0)
      compose
        .onAllNodesWithText("62,5", substring = true, useUnmergedTree = true)
        .assertCountEquals(1)
    } finally {
      Locale.setDefault(previous)
    }
  }

  @Test fun editContentLight() = capture("log_set_edit_light", ThemeMode.Light) { EditContent() }

  @Test fun editContentDark() = capture("log_set_edit_dark", ThemeMode.Dark) { EditContent() }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun editContentRussianFont1() =
    capture("log_set_edit_ru_font_1", ThemeMode.Light) { EditContent() }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun editContentRussianFont2() =
    capture("log_set_edit_ru_font_2", ThemeMode.Light) { EditContent() }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun metconRoundsAndRepsRussianFont1() =
    capture("log_metcon_rounds_reps_ru_font_1", ThemeMode.Light) {
      MetconContent(MetconInputMode.RoundsAndReps)
    }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun metconRoundsAndRepsRussianFont2() =
    capture("log_metcon_rounds_reps_ru_font_2", ThemeMode.Light) {
      MetconContent(MetconInputMode.RoundsAndReps)
    }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun metconTimeCappedRussianFont1() =
    capture("log_metcon_time_capped_ru_font_1", ThemeMode.Light) {
      MetconContent(MetconInputMode.Time, capped = true)
    }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun metconTimeCappedRussianFont2() =
    capture("log_metcon_time_capped_ru_font_2", ThemeMode.Light) {
      MetconContent(MetconInputMode.Time, capped = true)
    }

  @Test
  fun metconRoundsAndRepsLight() =
    capture("log_metcon_rounds_reps_light", ThemeMode.Light) {
      MetconContent(MetconInputMode.RoundsAndReps)
    }

  @Test
  fun metconRoundsAndRepsDark() =
    capture("log_metcon_rounds_reps_dark", ThemeMode.Dark) {
      MetconContent(MetconInputMode.RoundsAndReps)
    }

  @Test
  fun metconTimeLight() =
    capture("log_metcon_time_light", ThemeMode.Light) { MetconContent(MetconInputMode.Time) }

  @Test
  fun metconTimeCappedDark() =
    capture("log_metcon_time_capped_dark", ThemeMode.Dark) {
      MetconContent(MetconInputMode.Time, capped = true)
    }

  @Test
  fun metconRoundsLight() =
    capture("log_metcon_rounds_light", ThemeMode.Light) { MetconContent(MetconInputMode.Rounds) }

  @Test
  fun metconRoundsDark() =
    capture("log_metcon_rounds_dark", ThemeMode.Dark) { MetconContent(MetconInputMode.Rounds) }

  @Test
  fun blockButtonLight() =
    capture("log_block_done_light", ThemeMode.Light) { BlockDoneButton(false, {}) }

  @Test
  fun blockButtonDark() =
    capture("log_block_done_dark", ThemeMode.Dark) { BlockDoneButton(true, {}) }

  @Test
  fun `set edit sheet composes`() {
    compose.setContent { AppTheme { SetEditSheet(SetEditState(60.0, 5), {}, {}, {}) } }

    compose.onNodeWithText(label(R.string.log_edit_set)).assertIsDisplayed()
  }

  @Test
  fun `metcon result sheet composes`() {
    compose.setContent {
      AppTheme {
        MetconResultSheet(
          state = metconState(MetconInputMode.RoundsAndReps),
          onEvent = {},
          onSave = {},
          onDismiss = {},
        )
      }
    }

    compose.onNodeWithText(label(R.string.log_metcon_result)).assertIsDisplayed()
  }

  @Test
  fun `stepper buttons announce the edited value and send the step events`() {
    val setEvents = mutableListOf<SetEditEvent>()
    val metconEvents = mutableListOf<MetconResultEvent>()
    compose.setContent {
      AppTheme {
        Surface {
          Column {
            SetEditSheetContent(SetEditState(60.0, 5), onEvent = { setEvents.add(it) }, onSave = {})
            MetconResultSheetContent(
              state = metconState(MetconInputMode.Time),
              onEvent = { metconEvents.add(it) },
              onSave = {},
            )
          }
        }
      }
    }
    compose
      .onNodeWithContentDescription(label(R.string.log_increase, label(R.string.log_kg)))
      .assertIsDisplayed()
      .performClick()
    compose
      .onNodeWithContentDescription(label(R.string.log_decrease, label(R.string.log_kg)))
      .assertIsDisplayed()
      .performClick()
    assertEquals(listOf(SetEditEvent.KgIncremented, SetEditEvent.KgDecremented), setEvents)

    compose
      .onNodeWithContentDescription(label(R.string.log_increase, label(R.string.log_minutes)))
      .assertIsDisplayed()
      .performClick()
    assertEquals(listOf<MetconResultEvent>(MetconResultEvent.MinutesAdjusted(1)), metconEvents)
    compose.onAllNodes(hasText("−", substring = true)).assertCountEquals(0)
    compose.onAllNodes(hasText("+", substring = true)).assertCountEquals(0)
  }

  @Test
  fun `time cap label is inside the checkbox touch target`() {
    val events = mutableListOf<MetconResultEvent>()
    compose.setContent {
      AppTheme {
        MetconResultSheetContent(
          state = metconState(MetconInputMode.Time),
          onEvent = { events.add(it) },
          onSave = {},
        )
      }
    }
    compose.onNodeWithText(label(R.string.log_hit_time_cap)).assertIsDisplayed().performClick()
    assertEquals(listOf<MetconResultEvent>(MetconResultEvent.CappedOutChanged(true)), events)
  }

  @Test
  fun `capped time hides the clock steppers`() {
    compose.setContent {
      AppTheme {
        MetconResultSheetContent(state = metconState(MetconInputMode.Time, capped = true), {}, {})
      }
    }
    compose.onNodeWithText(label(R.string.log_minutes)).assertDoesNotExist()
    compose.onNodeWithText(label(R.string.log_seconds)).assertDoesNotExist()
    compose.onNodeWithText(label(R.string.log_hit_time_cap)).assertIsDisplayed()
    compose.onNodeWithText(label(R.string.log_rounds)).assertIsDisplayed()
    compose.onNodeWithText(label(R.string.log_extra_reps)).assertIsDisplayed()
  }

  @Test
  fun `stepper keeps the minus button put when the value grows from 9 to 10`() {
    var value by mutableStateOf(9)
    compose.setContent {
      AppTheme {
        Surface {
          StepperRow(
            label = label(R.string.log_kg),
            value = value.toString(),
            onDecrease = {},
            onIncrease = {},
          )
        }
      }
    }
    val decrease = label(R.string.log_decrease, label(R.string.log_kg))
    val before =
      compose.onNodeWithContentDescription(decrease).fetchSemanticsNode().boundsInRoot.left
    compose.runOnIdle { value = 10 }
    val after =
      compose.onNodeWithContentDescription(decrease).fetchSemanticsNode().boundsInRoot.left
    assertEquals(before, after)
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h800dp-xxhdpi", fontScale = 3f)
  fun `long value keeps stepper buttons fixed and on one row at narrow width`() {
    var value by mutableStateOf("9")
    compose.setContent {
      AppTheme {
        Surface {
          StepperRow(
            label = label(R.string.log_kg),
            value = value,
            onDecrease = {},
            onIncrease = {},
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }
    }
    val decrease = label(R.string.log_decrease, label(R.string.log_kg))
    val before = compose.onNodeWithContentDescription(decrease).fetchSemanticsNode().boundsInRoot
    compose.runOnIdle { value = "102.5" }
    val minus = compose.onNodeWithContentDescription(decrease).fetchSemanticsNode().boundsInRoot
    val amount = compose.onNodeWithText("102.5").fetchSemanticsNode().boundsInRoot
    val plus =
      compose
        .onNodeWithContentDescription(label(R.string.log_increase, label(R.string.log_kg)))
        .fetchSemanticsNode()
        .boundsInRoot
    assertEquals(before.left, minus.left)
    assertTrue(minus.right <= amount.left)
    assertTrue(amount.right <= plus.left)
    assertTrue(abs((minus.top + minus.bottom - amount.top - amount.bottom) / 2f) < 1f)
    assertTrue(abs((plus.top + plus.bottom - amount.top - amount.bottom) / 2f) < 1f)
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w300dp-h800dp-xxhdpi", fontScale = 3f)
  fun `tight sheet drops to xs padding instead of wrapping the stepper`() {
    compose.setContent {
      AppTheme { Surface { SetEditSheetContent(SetEditState(102.5, 5), {}, {}) } }
    }
    val title =
      compose.onNodeWithText(label(R.string.log_edit_set)).fetchSemanticsNode().boundsInRoot
    val minus =
      compose
        .onNodeWithContentDescription(label(R.string.log_decrease, label(R.string.log_kg)))
        .fetchSemanticsNode()
        .boundsInRoot
    val amount = compose.onNodeWithText("102.5").fetchSemanticsNode().boundsInRoot
    val plus =
      compose
        .onNodeWithContentDescription(label(R.string.log_increase, label(R.string.log_kg)))
        .fetchSemanticsNode()
        .boundsInRoot
    val pixelsPerDp = minus.width / AppTheme.sizes.touchTarget.value
    assertTrue(abs(title.left - AppTheme.spacing.xs.value * pixelsPerDp) < 1f)
    assertTrue(minus.right <= amount.left)
    assertTrue(amount.right <= plus.left)
    assertTrue(abs((minus.top + minus.bottom - amount.top - amount.bottom) / 2f) < 1f)
  }

  @Test
  fun `set rows expose talkback labels for tap and long press`() {
    compose.setContent {
      AppTheme { SetLogTable(sampleRows().take(1), onTap = {}, onLongPress = {}) }
    }
    val actions =
      compose
        .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick))[0]
        .fetchSemanticsNode()
        .config
    assertEquals(
      label(R.string.log_log_set),
      checkNotNull(actions[SemanticsActions.OnClick]).label,
    )
    assertEquals(
      label(R.string.log_edit_set),
      checkNotNull(actions[SemanticsActions.OnLongClick]).label,
    )
  }

  @Test
  fun `an informational row exposes no tap or long press actions`() {
    compose.setContent { AppTheme { SetLogTable(mixedRows(), onTap = {}, onLongPress = {}) } }

    // Only the run row of the mixed table is actionable; the jump row only describes the plan.
    compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)).assertCountEquals(1)
    compose
      .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick))
      .assertCountEquals(1)
  }

  @Test
  fun `done block is explained instead of a faded disabled button`() {
    compose.setContent { AppTheme { BlockDoneButton(done = true, onClick = {}) } }
    compose.onNodeWithText(label(R.string.log_block_done)).assertIsDisplayed()
    compose
      .onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
      .assertDoesNotExist()
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun setEditLargeFontLight() =
    capture("log_set_edit_large_font_light", ThemeMode.Light) { EditContent() }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun setEditLargeFontDark() =
    capture("log_set_edit_large_font_dark", ThemeMode.Dark) { EditContent() }

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun setEditLongValueLargeFontLight() =
    capture("log_set_edit_long_value_large_font_light", ThemeMode.Light) { LongValueEditContent() }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun metconTimeLargeFontLight() =
    capture("log_metcon_time_large_font_light", ThemeMode.Light) {
      MetconContent(MetconInputMode.Time)
    }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun metconTimeLargeFontDark() =
    capture("log_metcon_time_large_font_dark", ThemeMode.Dark) {
      MetconContent(MetconInputMode.Time)
    }

  private fun russianRows() =
    listOf(
      SetRowUi(0, 0, "Приседания со штангой на груди", 60.0, 5, 60.0, 5, true),
      SetRowUi(0, 1, "Приседания со штангой на груди", 60.0, 5, 62.5, 5, true),
      SetRowUi(1, 0, "Отжимания на параллельных брусьях", null, 12, null, 12, true),
    )

  /** The first row of [mixedRows] is a real run, so an all-run table is one row of it. */
  private fun allRunRows() = mixedRows().take(1)

  private fun mixedRows() =
    listOf(
      SetRowUi(
        itemIndex = 0,
        setIndex = 0,
        exerciseName = "Outdoor run",
        plannedKg = null,
        plannedReps = null,
        loggedKg = null,
        loggedReps = null,
        done = false,
        isRun = true,
        blockIndex = 0,
        plannedDistanceM = 2_100.0,
      ),
      SetRowUi(
        itemIndex = 1,
        setIndex = 0,
        exerciseName = "Box Jump",
        plannedKg = null,
        plannedReps = 8,
        loggedKg = null,
        loggedReps = null,
        done = false,
        blockIndex = 0,
        interactive = false,
      ),
    )

  private fun sampleRows() =
    listOf(
      SetRowUi(0, 0, "Back squat", 60.0, 5, 60.0, 5, true),
      SetRowUi(0, 1, "Back squat", 60.0, 5, 62.5, 5, true),
      SetRowUi(0, 2, "Back squat", 60.0, 5, null, null, false),
      SetRowUi(1, 0, "Push-up", null, 12, null, 12, true),
      SetRowUi(1, 1, "Push-up", null, 12, null, null, false),
      SetRowUi(1, 2, "Push-up", null, 12, null, null, false),
    )

  @Composable
  private fun EditContent() {
    SetEditSheetContent(SetEditState(62.5, 5), {}, {})
  }

  @Composable
  private fun LongValueEditContent() {
    SetEditSheetContent(SetEditState(102.5, 5), {}, {})
  }

  @Composable
  private fun MetconContent(mode: MetconInputMode, capped: Boolean = false) {
    MetconResultSheetContent(metconState(mode, capped), {}, {})
  }

  private fun metconState(mode: MetconInputMode, capped: Boolean = false) =
    MetconResultState(
      blockIndex = 1,
      mode = mode,
      timeCapSec = 600,
      rounds = 5,
      extraReps = 7,
      timeSec = 485,
      cappedOut = capped,
    )

  private fun label(resId: Int, vararg args: String): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId, *args)

  private fun capture(name: String, mode: ThemeMode, content: @Composable () -> Unit) {
    compose.setContent { AppTheme(ThemeSettings(mode = mode)) { Surface { content() } } }
    compose.waitForIdle()
    compose.assertNoMidWordLineBreaks(useUnmergedTree = true)
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }
}
