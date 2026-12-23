package com.nullnumber1.aifit.features.workout.acceptance

import android.content.Context
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.ui.testing.FadeEdge
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.model.BlockUi
import com.nullnumber1.aifit.features.workout.model.ItemUi
import com.nullnumber1.aifit.features.workout.preview.PreviewActionTags
import com.nullnumber1.aifit.features.workout.preview.PreviewUiState
import com.nullnumber1.aifit.features.workout.preview.WorkoutPreviewScreen
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val CURSOR_LAND = "w891dp-h411dp-land-xxhdpi"
private const val CURSOR_CHANGE = "Shorter, please"
private val previewKeyboard = 200.dp

/** Acceptance tests of #722 on the preview, where the feedback field scrolls with the plan. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-$CURSOR_LAND")
class PreviewCursorLineAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val field = TextFieldState(CURSOR_CHANGE)

  private val stage by lazy {
    CursorLineStage(
      compose,
      PreviewActionTags.SCROLL,
      ApplicationProvider.getApplicationContext<Context>()
        .getString(R.string.preview_feedback_label),
      hasSetTextAction(),
    ) { _, _ ->
      WorkoutPreviewScreen(plan, {}, {}, { _, _ -> }, {}, {}, { _, _ -> }, field, {}, {})
    }
  }

  @Test
  fun `the cursor moved under the top fade in landscape ends clear of it`() =
    assertMovedCursorClear(FadeEdge.Top)

  @Test
  fun `the cursor moved under the bottom fade in landscape ends clear of it`() =
    assertMovedCursorClear(FadeEdge.Bottom)

  @Test
  @Config(qualifiers = "ru-$CURSOR_LAND")
  fun `the cursor moved under the bottom fade in Russian landscape ends clear of it`() =
    assertMovedCursorClear(FadeEdge.Bottom)

  private fun assertMovedCursorClear(edge: FadeEdge) {
    stage.open(CURSOR_CHANGE)
    stage.focusLine(0, previewKeyboard)
    stage.placeUnderFade(0, edge)

    stage.pressLeft()

    stage.assertCursorLineClear("after the move")
  }

  private companion object {
    val plan =
      PreviewUiState.Content(
        title = "Full body",
        rationale = "Push and pull in balance.",
        estimatedMinutes = 45,
        blocks = List(4, ::block),
        feedback = CURSOR_CHANGE,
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
