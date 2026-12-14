package com.nullnumber1.aifit.features.workout.log

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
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
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class LogScreenshotTest {

  @get:Rule val compose = createComposeRule()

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
