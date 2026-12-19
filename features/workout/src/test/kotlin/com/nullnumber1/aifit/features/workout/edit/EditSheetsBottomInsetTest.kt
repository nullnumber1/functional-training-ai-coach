package com.nullnumber1.aifit.features.workout.edit

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.ui.testing.assertLastElementClearsNavigationBar
import com.nullnumber1.aifit.core.ui.testing.renderSheetWithNavigationBar
import com.nullnumber1.aifit.features.workout.R
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The last control of the timer editor and exercise picker sheets must end above the navigation
 * bar, both for the gesture bar and the taller button bar, in both locales and at normal and double
 * font size. The real sheets are rendered, not only their content, because the inset is captured
 * outside Material3.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = EN_QUALIFIERS)
class EditSheetsBottomInsetTest {

  @get:Rule val compose = createComposeRule()

  @Test fun `sheets clear the gesture navigation bar`() = checkAllSheets(GESTURE_NAV_DP)

  @Test fun `sheets clear the button navigation bar`() = checkAllSheets(BUTTON_NAV_DP)

  @Test
  @Config(qualifiers = EN_QUALIFIERS, fontScale = 2f)
  fun `sheets clear the gesture navigation bar at double font size`() =
    checkAllSheets(GESTURE_NAV_DP)

  @Test
  @Config(qualifiers = EN_QUALIFIERS, fontScale = 2f)
  fun `sheets clear the button navigation bar at double font size`() = checkAllSheets(BUTTON_NAV_DP)

  @Test
  @Config(qualifiers = RU_QUALIFIERS)
  fun `Russian sheets clear the gesture navigation bar`() = checkAllSheets(GESTURE_NAV_DP)

  @Test
  @Config(qualifiers = RU_QUALIFIERS)
  fun `Russian sheets clear the button navigation bar`() = checkAllSheets(BUTTON_NAV_DP)

  @Test
  @Config(qualifiers = RU_QUALIFIERS, fontScale = 2f)
  fun `Russian sheets clear the gesture navigation bar at double font size`() =
    checkAllSheets(GESTURE_NAV_DP)

  @Test
  @Config(qualifiers = RU_QUALIFIERS, fontScale = 2f)
  fun `Russian sheets clear the button navigation bar at double font size`() =
    checkAllSheets(BUTTON_NAV_DP)

  private fun checkAllSheets(navBarDp: Int) {
    val cases = sheetCases()
    val selected = mutableStateOf(0)
    compose.renderSheetWithNavigationBar(navBarDp) { cases[selected.value].content() }
    cases.forEachIndexed { index, sheet ->
      compose.runOnIdle { selected.value = index }
      sheet.scrollToLastElement()
      compose.assertLastElementClearsNavigationBar(sheet.lastElement(), navBarDp, sheet.name)
    }
  }

  private fun sheetCases(): List<SheetCase> =
    listOf(
      SheetCase(
        name = "TimerEditSheet",
        content = {
          TimerEditSheet(
            state =
              TimerEditState(
                format = BlockFormat.Intervals,
                timer = TimerSpec(null, null, null, 30, 15, 8),
              ),
            onEvent = {},
            onSave = {},
            onDismiss = {},
          )
        },
        lastElement = { compose.onNodeWithText(label(R.string.workout_edit_save)) },
      ),
      SheetCase(
        name = "ExercisePickerSheet",
        content = {
          ExercisePickerSheet(
            options = pickerOptions,
            query = "",
            onQueryChange = {},
            onPick = {},
            onDismiss = {},
          )
        },
        // The picker rows are a lazy list: compose the last row before measuring it.
        scrollToLastElement = {
          compose
            .onNode(hasScrollToIndexAction())
            .performScrollToNode(hasText(pickerOptions.last().name))
        },
        lastElement = { compose.onNodeWithText(pickerOptions.last().name) },
      ),
    )

  private fun label(id: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id)

  private data class SheetCase(
    val name: String,
    val content: @Composable () -> Unit,
    val lastElement: () -> SemanticsNodeInteraction,
    val scrollToLastElement: () -> Unit = {},
  )

  private companion object {
    val pickerOptions =
      (1..12).map { index ->
        ExerciseOption(
          id = "synthetic-$index",
          name = "Synthetic exercise $index with a long name",
          pattern = MovementPattern.Squat,
        )
      }
  }
}

private const val EN_QUALIFIERS = "en-w411dp-h480dp-xxhdpi"
private const val RU_QUALIFIERS = "ru-w411dp-h480dp-xxhdpi"
private const val GESTURE_NAV_DP = 24
private const val BUTTON_NAV_DP = 48
