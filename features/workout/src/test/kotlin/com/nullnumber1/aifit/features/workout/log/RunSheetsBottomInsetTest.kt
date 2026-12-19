package com.nullnumber1.aifit.features.workout.log

import android.content.Context
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.testing.assertLastElementClearsNavigationBar
import com.nullnumber1.aifit.core.ui.testing.renderSheetWithNavigationBar
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.model.BlockUi
import com.nullnumber1.aifit.features.workout.model.ItemUi
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustSheet
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustments
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * A long run or log sheet must end above the navigation bar, not under the gesture or button area.
 * The real modal window is rendered in every case because the inset is captured outside Material3.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h480dp-xxhdpi")
class RunSheetsBottomInsetTest {

  @get:Rule val compose = createComposeRule()

  @Test fun `sheets clear the gesture navigation bar`() = checkAllSheets(24)

  @Test
  @Config(qualifiers = "en-w411dp-h480dp-xxhdpi", fontScale = 2f)
  fun `sheets clear the button navigation bar at double font size`() = checkAllSheets(48)

  @Test
  @Config(qualifiers = "ru-w411dp-h480dp-xxhdpi")
  fun `Russian sheets clear the button navigation bar`() = checkAllSheets(48)

  @Test
  @Config(qualifiers = "ru-w411dp-h480dp-xxhdpi", fontScale = 2f)
  fun `Russian sheets clear the gesture navigation bar at double font size`() = checkAllSheets(24)

  private fun checkAllSheets(navBarDp: Int) {
    val cases =
      listOf(
        SheetCase(
          name = "adjust",
          content = {
            RunAdjustSheet(
              draft = tallAdjustDraft(),
              onEvent = {},
              onDismiss = {},
              snackbarHostState = remember { SnackbarHostState() },
            )
          },
          lastElement = {
            compose.onNodeWithContentDescription(
              label(R.string.preview_add_exercise_description, 3),
            )
          },
        ),
        SheetCase(
          name = "run log",
          content = {
            RunLogSheet(
              state = RunLogState(0, 0, 0, RunDistanceUnit.Kilometers, "21.1", "1:29:37"),
              onEvent = {},
              onSave = {},
              onDismiss = {},
            )
          },
          lastElement = { compose.onNodeWithText(label(R.string.log_save)) },
        ),
        SheetCase(
          name = "set edit",
          content = { SetEditSheet(SetEditState(102.5, 12), {}, {}, {}) },
          lastElement = { compose.onNodeWithText(label(R.string.log_save)) },
        ),
        SheetCase(
          name = "metcon result",
          content = {
            MetconResultSheet(
              state = MetconResultState(1, MetconInputMode.RoundsAndReps, 600, 5, 7, 0, false),
              onEvent = {},
              onSave = {},
              onDismiss = {},
            )
          },
          lastElement = { compose.onNodeWithText(label(R.string.log_save)) },
        ),
      )
    val selected = mutableStateOf(0)
    compose.renderSheetWithNavigationBar(navBarDp) { cases[selected.value].content() }
    cases.forEachIndexed { index, sheet ->
      compose.runOnIdle { selected.value = index }
      compose.assertLastElementClearsNavigationBar(sheet.lastElement(), navBarDp, sheet.name)
    }
  }

  /** Three blocks of three items make the Adjust sheet taller than the short window. */
  private fun tallAdjustDraft(): RunAdjustments =
    RunAdjustments(
      blocks =
        (0 until 3).map { block ->
          BlockUi(
            index = block,
            kind = BlockKind.Strength,
            format = BlockFormat.Sets,
            timer = TimerSpec(null, null, null, null, null, null),
            items =
              (0 until 3).map { item ->
                ItemUi(
                  index = item,
                  name = "Synthetic exercise $block $item",
                  item =
                    Item(
                      exerciseId = "synthetic-$block-$item",
                      newExercise = null,
                      sets = 3,
                      reps = 10,
                      timeSec = null,
                      distanceM = null,
                      calories = null,
                      load = null,
                      restSec = null,
                      note = null,
                    ),
                  suggestion = false,
                )
              },
            note = null,
            completed = false,
            locked = false,
          )
        },
      feedback = "Less pressing today",
      dictationButton = DictationButtonState.Idle,
    )

  private fun label(id: Int, vararg args: Any): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id, *args)

  private data class SheetCase(
    val name: String,
    val content: @Composable () -> Unit,
    val lastElement: () -> SemanticsNodeInteraction,
  )
}
