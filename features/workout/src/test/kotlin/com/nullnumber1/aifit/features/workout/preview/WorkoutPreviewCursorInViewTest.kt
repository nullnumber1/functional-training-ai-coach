package com.nullnumber1.aifit.features.workout.preview

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.ui.testing.assertCursorMoveKeepsAccessibleText
import com.nullnumber1.aifit.core.ui.testing.assertFingerScrollWinsOverCursor
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.model.BlockUi
import com.nullnumber1.aifit.features.workout.model.ItemUi
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The feedback field that scrolls with the plan in a low window (#722). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w891dp-h411dp-land-xxhdpi")
class WorkoutPreviewCursorInViewTest {
  @get:Rule val compose = createComposeRule()

  private val feedback = TextFieldState(FEEDBACK)
  private var keyboard by mutableStateOf(0.dp)

  @Test
  fun fingerScrollWins() {
    render()
    compose.assertFingerScrollWinsOverCursor(field(), scroll(), line = 0, textTop = textTop())
  }

  @Test
  fun fingerScrollWinsWhileTheKeyboardOpens() {
    render()
    compose.assertFingerScrollWinsOverCursor(field(), scroll(), line = 0, textTop = textTop()) {
      keyboard = KEYBOARD * it
    }
  }

  @Test
  fun movedCursorKeepsTheAccessibleText() {
    render()
    field().performScrollTo().performClick()
    compose.assertCursorMoveKeepsAccessibleText(field())
  }

  // The pinned layout keeps a measured copy of its actions; only the placed node is on screen.
  private fun field() =
    compose.onNode(hasSetTextAction() and SemanticsMatcher("is placed") { it.layoutInfo.isPlaced })

  private fun scroll() = compose.onNodeWithTag(PreviewActionTags.SCROLL)

  /** The outlined field keeps half of its label above the border and 16 dp above the text. */
  private fun textTop() = with(compose.density) { HALF_LABEL.toDp() } + 16.dp

  private fun render() {
    compose.setContent {
      val bottom = with(compose.density) { keyboard.roundToPx() }
      val insets =
        WindowInsetsCompat.Builder()
          .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, bottom))
          .setVisible(WindowInsetsCompat.Type.ime(), bottom > 0)
          .build()
      DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(insets)) {
        AppTheme {
          Surface {
            WorkoutPreviewScreen(PLAN, {}, {}, { _, _ -> }, {}, {}, { _, _ -> }, feedback, {}, {})
          }
        }
      }
    }
    compose.waitForIdle()
  }

  private companion object {
    val KEYBOARD = 200.dp
    val HALF_LABEL = 8.sp
    const val FEEDBACK = "Shorter, please"
    val PLAN =
      PreviewUiState.Content(
        title = "Synthetic workout",
        rationale = "Synthetic rationale.",
        estimatedMinutes = 45,
        blocks = List(4, ::block),
        feedback = FEEDBACK,
        reworking = false,
        reworkError = null,
      )

    fun block(index: Int) =
      BlockUi(
        index = index,
        kind = BlockKind.Strength,
        format = BlockFormat.Sets,
        timer = TimerSpec(null, null, null, null, null, null),
        items =
          listOf(
            ItemUi(
              0,
              "Squat $index",
              Item("synthetic", null, 3, 8, null, null, null, null, null, null),
              false,
            ),
          ),
        note = null,
        completed = false,
        locked = false,
      )
  }
}
