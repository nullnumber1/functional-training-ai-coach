package com.nullnumber1.aifit.features.checkin.today

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.ui.R as CoreR
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.checkin.R
import com.nullnumber1.aifit.features.checkin.generation.GenerationErrorKind
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** During a workout Today offers only to continue it and says why (F7, #699). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class TodayScreenActiveWorkoutTest {
  @get:Rule val compose = createComposeRule()

  private val events = mutableListOf<String>()
  private val placed = SemanticsMatcher("is placed") { it.layoutInfo.isPlaced }

  @Test fun `other starts are disabled with a reason`() = assertBlocked()

  @Test
  @Config(qualifiers = "en-w411dp-h450dp-xxhdpi")
  fun `other starts are disabled with a reason in compact height`() = assertBlocked(scroll = true)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `other starts are disabled with a reason at double font`() = assertBlocked(scroll = true)

  @Test
  fun `a workout that is not started blocks nothing`() {
    setContent(inProgress = false)

    compose.onNodeWithText(label(CoreR.string.workout_in_progress_first)).assertDoesNotExist()
    compose.onNodeWithText(label(R.string.today_generate_new)).assertIsEnabled().performClick()
    compose.onNodeWithText(label(R.string.today_start_run)).assertIsEnabled().performClick()

    assertEquals(listOf("generate", "run"), events)
  }

  @Test
  fun `a failed generation cannot be retried during a workout but can be dismissed`() {
    setContent(inProgress = true, error = GenerationErrorKind.Offline)

    compose.onNodeWithText(label(R.string.today_retry)).assertIsNotEnabled()
    compose.onNodeWithText(label(R.string.today_dismiss_error)).assertIsEnabled().performClick()

    assertEquals(listOf("dismiss"), events)
  }

  @Test
  fun `settings stay reachable from the error during a workout`() {
    setContent(inProgress = true, error = GenerationErrorKind.Unauthorized)

    compose.onNodeWithText(label(R.string.today_settings)).assertIsEnabled().performClick()

    assertEquals(listOf("settings"), events)
  }

  private fun assertBlocked(scroll: Boolean = false) {
    setContent(inProgress = true)

    val notice = shown(CoreR.string.workout_in_progress_first)
    if (scroll) notice.performScrollTo()
    notice.assertIsDisplayed()
    listOf(R.string.today_generate_new, R.string.today_start_run).forEach { id ->
      val action = shown(id)
      if (scroll) action.performScrollTo()
      action.assertIsNotEnabled().performClick()
    }
    shown(R.string.today_continue).assertIsEnabled()

    assertEquals(emptyList(), events)
  }

  /** Today also measures a copy of its actions; only the placed ones count. */
  private fun shown(id: Int) = compose.onNode(hasText(label(id)) and placed)

  private fun label(id: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id)

  private fun setContent(inProgress: Boolean, error: GenerationErrorKind? = null) {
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
            state = TodayUiState.Ready(next, 5, false, error, DayPart.Evening, false),
            onOpenNext = { events += "continue" },
            onCheckin = { events += "generate" },
            onGenerateWithoutCheckin = { events += "generate-without" },
            onOpenSettings = { events += "settings" },
            onRetry = { events += "retry" },
            onCancel = { events += "cancel" },
            onDismissError = { events += "dismiss" },
            onStartRun = { events += "run" },
            onRetryRunPlaces = {},
            onOpenRunSettings = {},
            onOpenWorkout = {},
            onOpenBlock = {},
          )
        }
      }
    }
  }
}
