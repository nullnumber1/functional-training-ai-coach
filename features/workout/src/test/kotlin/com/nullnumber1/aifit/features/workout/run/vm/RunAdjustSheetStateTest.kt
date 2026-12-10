package com.nullnumber1.aifit.features.workout.run.vm

import android.content.Context
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.model.PlanUiMapper
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Keyboard-facing behaviour of the Adjust sheet; Robolectric has no IME of its own. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunAdjustSheetStateTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `long adjust sheet opens fully expanded`() {
    compose.mainClock.autoAdvance = false
    lateinit var sheetState: SheetState
    compose.setContent {
      AppTheme {
        sheetState = rememberRunAdjustSheetState()
        ModalBottomSheet(onDismissRequest = {}, sheetState = sheetState) {
          RunAdjustSheetContent(longDraft, {}, SnackbarHostState())
        }
      }
    }
    compose.waitForIdle()
    // Drive the show animation to its end; the default enabled values would stop at
    // PartiallyExpanded.
    compose.mainClock.advanceTimeBy(5_000)
    compose.waitForIdle()

    assertEquals(SheetValue.Expanded, sheetState.currentValue)
  }

  @Test
  fun `feedback field takes focus on tap and stays displayed`() {
    compose.setContent {
      AppTheme { Surface { RunAdjustSheetContent(longDraft, {}, SnackbarHostState()) } }
    }

    val field = compose.onNode(hasSetTextAction())
    field.performClick()
    field.assertIsFocused()
    compose.onNodeWithText(label(R.string.preview_feedback_label)).assertIsDisplayed()
  }

  /** Three blocks of three items make the sheet taller than half the screen. */
  private val longDraft =
    RunAdjustments(
      blocks =
        PlanUiMapper.map(
          WorkoutPlan(
            title = "Synthetic run",
            rationale = "Synthetic rationale.",
            estimatedMinutes = 40,
            blocks =
              List(3) { block ->
                Block(
                  kind = BlockKind.Strength,
                  format = BlockFormat.Sets,
                  timer = TimerSpec(null, null, null, null, null, null),
                  items =
                    List(3) { item ->
                      Item(
                        "exercise-$block-$item",
                        null,
                        3,
                        10,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                      )
                    },
                  note = null,
                )
              },
          ),
          (0 until 3)
            .flatMap { block ->
              (0 until 3).map { item -> "exercise-$block-$item" to "Synthetic item $block $item" }
            }
            .toMap(),
          emptySet(),
          emptySet(),
        ),
      feedback = "Less pressing",
      dictationButton = DictationButtonState.Idle,
    )

  private fun label(resId: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId)
}
