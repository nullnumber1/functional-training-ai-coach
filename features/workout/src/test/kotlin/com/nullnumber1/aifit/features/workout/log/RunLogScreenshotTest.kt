package com.nullnumber1.aifit.features.workout.log

import android.content.Context
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.workout.R
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Run log rows and the manual entry sheet in both themes (F8, F18). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunLogScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test fun runTableLight() = capture("log_run_table_light", ThemeMode.Light) { RunTable() }

  @Test fun runTableDark() = capture("log_run_table_dark", ThemeMode.Dark) { RunTable() }

  @Test
  fun runSheetLight() =
    capture("log_run_sheet_light", ThemeMode.Light, guardThemes = true) { RunSheetContent() }

  @Test
  fun runSheetDark() =
    capture("log_run_sheet_dark", ThemeMode.Dark, guardThemes = true) { RunSheetContent() }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun runTableRussianFont1() =
    capture("log_run_table_ru_font_1", ThemeMode.Light) { RussianRunTable() }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun runTableRussianFont2() =
    capture("log_run_table_ru_font_2", ThemeMode.Light) { RussianRunTable() }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun runSheetRussianFont1() =
    capture("log_run_sheet_ru_font_1", ThemeMode.Light, guardThemes = true) {
      RussianRunSheetContent()
    }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun runSheetRussianFont2() =
    capture("log_run_sheet_ru_font_2", ThemeMode.Light, guardThemes = true) {
      RussianRunSheetContent()
    }

  @Test
  fun `the modal run sheet composes`() {
    compose.setContent {
      AppTheme {
        RunLogSheet(
          state = RunLogState(0, 0, 0, RunDistanceUnit.Kilometers, "2.1", "11:30"),
          onEvent = {},
          onSave = {},
          onDismiss = {},
        )
      }
    }

    compose.onNodeWithText(label(R.string.log_run_result)).assertIsDisplayed()
  }

  @Test
  fun `the sheet shows the computed pace as a chip with unit words`() {
    compose.setContent { AppTheme { Surface { RunSheetContent() } } }

    compose.onNodeWithText(label(R.string.log_pace)).assertIsDisplayed()
    compose.onNodeWithContentDescription(PACE_DESCRIPTION, substring = true).assertIsDisplayed()
    compose.onAllNodes(hasText("/", substring = true)).assertCountEquals(0)
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h500dp-xxhdpi")
  fun `distance field and save stay above the keyboard`() {
    val ime = mutableStateOf(0)
    compose.setContent {
      val insets =
        WindowInsetsCompat.Builder()
          .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, ime.value))
          .build()
      DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(insets)) {
        // A real sheet window is height-bounded; the content must scroll inside it.
        AppTheme { Surface(Modifier.fillMaxHeight()) { RunSheetContent() } }
      }
    }
    val keyboardPx = with(compose.density) { KEYBOARD_DP.dp.toPx() }.toInt()
    val screenHeight = compose.onAllNodes(isRoot()).fetchSemanticsNodes().first().size.height
    val keyboardTop = screenHeight.toFloat() - keyboardPx
    val distance = compose.onAllNodes(hasSetTextAction())[0]
    distance.performTextReplacement("2.1")
    compose.runOnIdle { ime.value = keyboardPx }
    repeat(FRAMES_TO_SETTLE) { compose.mainClock.advanceTimeByFrame() }
    compose.waitForIdle()

    val save =
      compose
        .onNodeWithText(label(R.string.log_save))
        .performScrollTo()
        .fetchSemanticsNode()
        .boundsInRoot
    val field = distance.fetchSemanticsNode().boundsInRoot
    assertTrue("field was clipped: $field", field.top >= 0f && field.bottom <= keyboardTop)
    assertTrue(
      "save was clipped: $save, keyboardTop=$keyboardTop, screen=$screenHeight, ime=$keyboardPx",
      save.top >= 0f && save.bottom <= keyboardTop,
    )
    assertTrue("field and save overlap", field.bottom <= save.top)
  }

  @Composable
  private fun RunTable() {
    SetLogTable(
      rows = listOf(runRow(setIndex = 0, done = true), runRow(setIndex = 1, done = false)),
      onTap = {},
      onLongPress = {},
    )
  }

  @Composable
  private fun RunSheetContent() {
    RunLogSheetContent(
      RunLogState(0, 0, 0, RunDistanceUnit.Kilometers, "2.1", "11:30"),
      {},
      {},
    )
  }

  @Composable
  private fun RussianRunTable() {
    SetLogTable(
      rows =
        listOf(russianRunRow(setIndex = 0, done = true), russianRunRow(setIndex = 1, done = false)),
      onTap = {},
      onLongPress = {},
    )
  }

  @Composable
  private fun RussianRunSheetContent() {
    RunLogSheetContent(
      RunLogState(0, 0, 0, RunDistanceUnit.Kilometers, "21,1", "1:29:37"),
      {},
      {},
    )
  }

  private fun russianRunRow(setIndex: Int, done: Boolean) =
    SetRowUi(
      itemIndex = 0,
      setIndex = setIndex,
      exerciseName = "Бег по пересечённой местности с рюкзаком",
      plannedKg = null,
      plannedReps = null,
      loggedKg = null,
      loggedReps = null,
      done = done,
      isRun = true,
      blockIndex = 0,
      plannedDistanceM = 21_100.0,
      plannedTimeSec = 5_377,
      loggedDistanceM = 21_100.0.takeIf { done },
      loggedTimeSec = 5_377.takeIf { done },
    )

  private fun runRow(setIndex: Int, done: Boolean) =
    SetRowUi(
      itemIndex = 0,
      setIndex = setIndex,
      exerciseName = "Outdoor run",
      plannedKg = null,
      plannedReps = null,
      loggedKg = null,
      loggedReps = null,
      done = done,
      isRun = true,
      blockIndex = 0,
      plannedDistanceM = 2_100.0,
      plannedTimeSec = 720,
      loggedDistanceM = 2_100.0.takeIf { done },
      loggedTimeSec = 690.takeIf { done },
    )

  private fun label(id: Int, vararg args: String): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id, *args)

  private fun capture(
    name: String,
    mode: ThemeMode,
    guardThemes: Boolean = false,
    content: @Composable () -> Unit,
  ) {
    val settings = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent { AppTheme(settings.value) { Surface { content() } } }
    compose.waitForIdle()
    compose.assertNoMidWordLineBreaks(useUnmergedTree = true)
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    if (guardThemes) compose.assertContrastGuardAcrossThemes(settings)
  }

  private companion object {
    const val PACE_DESCRIPTION = "5 min 28 s per km"
    const val KEYBOARD_DP = 240
    const val FRAMES_TO_SETTLE = 3
  }
}
