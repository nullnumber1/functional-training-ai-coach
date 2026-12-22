package com.nullnumber1.aifit.features.checkin.today

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class TodayScreenFirstWorkoutTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `in progress first workout says it is in progress in English`() {
    setContent(inProgress = true)

    compose.onNodeWithText("Your first workout is in progress").assertExists()
    compose.onNodeWithText("Your first workout is ready").assertDoesNotExist()
    compose.onNodeWithText("In progress").assertExists()
    compose.onNodeWithText("Continue").assertExists()
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `in progress first workout says it is in progress in Russian`() {
    setContent(inProgress = true)

    compose.onNodeWithText("Первая тренировка в процессе").assertExists()
    compose.onNodeWithText("Первая тренировка готова").assertDoesNotExist()
    compose.onNodeWithText("В процессе").assertExists()
    compose.onNodeWithText("Продолжить").assertExists()
  }

  @Test
  fun `first workout still says ready before it starts`() {
    setContent(inProgress = false)

    compose.onNodeWithText("Your first workout is ready").assertExists()
    compose.onNodeWithText("Your first workout is in progress").assertDoesNotExist()
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `first workout still says ready before it starts in Russian`() {
    setContent(inProgress = false)

    compose.onNodeWithText("Первая тренировка готова").assertExists()
    compose.onNodeWithText("Первая тренировка в процессе").assertDoesNotExist()
  }

  @Test
  fun `in progress workout with a finished history keeps the last workout greeting`() {
    setContent(inProgress = true, daysSinceLast = 5)

    compose.onNodeWithText("Last workout 5\u00A0days ago").assertExists()
    compose.onNodeWithText("Your first workout is in progress").assertDoesNotExist()
  }

  private fun setContent(inProgress: Boolean, daysSinceLast: Int? = null) {
    val next =
      NextWorkoutUi(
        "synthetic-workout",
        "Air Runner Intervals",
        45,
        listOf(BlockLine(BlockKind.Warmup, BlockFormat.Flow, 3)),
        inProgress,
      )
    compose.setContent {
      AppTheme {
        Surface {
          TodayScreen(
            TodayUiState.Ready(next, daysSinceLast, false, null, DayPart.Evening),
            {},
            {},
            {},
            {},
            {},
          )
        }
      }
    }
  }
}
