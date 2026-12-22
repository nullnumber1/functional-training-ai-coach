package com.nullnumber1.aifit.features.workout.preview

import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.math.abs
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The expanded shared-element title uses the same horizontal gutter as the plan column. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
class WorkoutPreviewTitleInsetsTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `expanded title aligns with the content column on both sides`() {
    compose.setContent {
      AppTheme {
        Surface {
          WorkoutPreviewScreen(
            PreviewUiState.Content(
              title = "Силовая тренировка всего тела",
              rationale = "A short plan for the test.",
              estimatedMinutes = 45,
              blocks = emptyList(),
              feedback = "",
              reworking = false,
              reworkError = null,
            ),
            {},
            {},
            { _, _ -> },
            {},
            {},
            { _, _ -> },
            rememberTextFieldState(),
            {},
            {},
            workoutId = ID,
          )
        }
      }
    }
    compose.waitForIdle()

    val title = compose.onNodeWithTag(PREVIEW_TITLE_EXPANDED).fetchSemanticsNode().boundsInRoot
    val column = compose.onNodeWithTag(PREVIEW_CONTENT_COLUMN_TAG).fetchSemanticsNode().boundsInRoot
    val tolerance = with(compose.density) { 1.dp.toPx() }

    assertTrue(
      abs(title.left - column.left) <= tolerance,
      "title left ${title.left} differs from column left ${column.left}",
    )
    assertTrue(
      abs(title.right - column.right) <= tolerance,
      "title right ${title.right} differs from column right ${column.right}",
    )
  }

  private companion object {
    const val ID = "synthetic-workout"
  }
}
