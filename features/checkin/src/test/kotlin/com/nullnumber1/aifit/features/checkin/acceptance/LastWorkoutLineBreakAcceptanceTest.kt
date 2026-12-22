package com.nullnumber1.aifit.features.checkin.acceptance

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.checkin.R
import com.nullnumber1.aifit.features.checkin.today.BlockLine
import com.nullnumber1.aifit.features.checkin.today.DayPart
import com.nullnumber1.aifit.features.checkin.today.NextWorkoutUi
import com.nullnumber1.aifit.features.checkin.today.TodayScreen
import com.nullnumber1.aifit.features.checkin.today.TodayUiState
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Acceptance tests of #641 on Today: no line of the "last workout" text ends with the number. The
 * text stands in two places: under the title without a workout and in the greeting above a plan.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
class LastWorkoutLineBreakAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val context: Context = ApplicationProvider.getApplicationContext()
  private var days by mutableIntStateOf(4)

  private val plan =
    NextWorkoutUi(
      "synthetic-workout",
      "Силовая",
      45,
      listOf(BlockLine(BlockKind.Strength, BlockFormat.Sets, 2)),
      false,
    )

  @Test fun `without a workout 4 days stay together at 411 dp`() = checkWithoutWorkout(4)

  @Test fun `above a plan 4 days stay together at 411 dp`() = checkAbovePlan(4)

  @Test
  @Config(qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `without a workout 4 days stay together at 360 dp`() = checkWithoutWorkout(4)

  @Test
  @Config(qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `above a plan 4 days stay together at 360 dp`() = checkAbovePlan(4)

  @Test
  fun `without a workout other day counts stay together at 411 dp`() =
    checkWithoutWorkout(1, 2, 5, 11, 21, 100)

  @Test
  fun `above a plan other day counts stay together at 411 dp`() =
    checkAbovePlan(1, 2, 5, 11, 21, 100)

  @Test
  @Config(qualifiers = "ru-w320dp-h800dp-xxhdpi", fontScale = 2f)
  fun `without a workout long day counts stay together at 320 dp`() =
    checkWithoutWorkout(11, 21, 100)

  @Test
  @Config(qualifiers = "ru-w320dp-h800dp-xxhdpi", fontScale = 2f)
  fun `above a plan long day counts stay together at 320 dp`() = checkAbovePlan(11, 21, 100)

  @Test
  @Config(qualifiers = "en-w320dp-h800dp-xxhdpi", fontScale = 2f)
  fun `in English long day counts stay together without a workout`() =
    checkWithoutWorkout(11, 21, 100)

  @Test
  @Config(qualifiers = "en-w320dp-h800dp-xxhdpi", fontScale = 2f)
  fun `in English long day counts stay together above a plan`() = checkAbovePlan(11, 21, 100)

  private fun checkWithoutWorkout(vararg counts: Int) = check(null, counts)

  private fun checkAbovePlan(vararg counts: Int) = check(plan, counts)

  private fun check(next: NextWorkoutUi?, counts: IntArray) {
    days = counts.first()
    compose.setContent {
      val state = TodayUiState.Ready(next, days, false, null, DayPart.Evening)
      AppTheme { Surface { TodayScreen(state, {}, {}, {}, {}, {}) } }
    }
    counts.forEach { count ->
      compose.runOnIdle { days = count }
      compose.waitForIdle()
      val lines = lines(count)
      val parted = lines.filter { it.trim().lastOrNull()?.isDigit() == true }
      assertTrue(parted.isEmpty(), "lines that end with the number: $parted")
      // Joining more words than fit on one line would break a word instead.
      val cut = lines.dropLast(1).filter { !it.last().isWhitespace() }
      assertTrue(cut.isEmpty(), "lines that end inside a word: $cut")
    }
  }

  /** The text as it is drawn, line by line. */
  private fun lines(count: Int): List<String> {
    val text = context.resources.getQuantityString(R.plurals.today_last_workout_days, count, count)
    val node = compose.onNode(hasText(text), useUnmergedTree = true).fetchSemanticsNode()
    val layouts = mutableListOf<TextLayoutResult>()
    val drawn = node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
    assertTrue(drawn == true, "no text layout for \"$text\"")
    val layout = layouts.single()
    return (0 until layout.lineCount).map { line ->
      text.substring(layout.getLineStart(line), layout.getLineEnd(line))
    }
  }
}
