package com.nullnumber1.aifit.features.checkin.today

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.EmptyStateTags
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.checkin.R
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The no-workout Today state is a real empty state: the shared anchor, a supporting last-workout
 * line, and a primary action with an icon whose wrapped label stays centered.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class TodayNoWorkoutStateTest {

  @get:Rule val compose = createComposeRule()

  private val context: Context = ApplicationProvider.getApplicationContext()

  @Test
  fun `English empty state is anchored and keeps the primary icon`() = checkNoWorkout(days = 5)

  @Test
  @Config(fontScale = 2f)
  fun `English double font empty state is anchored and keeps the primary icon`() =
    checkNoWorkout(days = 5)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `Russian empty state is anchored and keeps the primary icon`() = checkNoWorkout(days = 5)

  @Test
  @Config(qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `Russian double font narrow primary label wraps centered`() {
    checkNoWorkout(days = 5)
    val layout = primaryLabelLayout()
    assertTrue("the primary label did not wrap: ${layout.lineCount} line(s)", layout.lineCount >= 2)
    val tolerance = with(compose.density) { 1.dp.toPx() }
    for (line in 0 until layout.lineCount) {
      val left = layout.getLineLeft(line)
      val right = layout.size.width - layout.getLineRight(line)
      assertTrue(
        "line $line of '${label(R.string.today_checkin_generate)}' is not centered: " +
          "left $left, right $right",
        abs(left - right) <= tolerance,
      )
    }
  }

  private fun checkNoWorkout(days: Int?) {
    compose.setContent {
      AppTheme {
        Surface {
          TodayScreen(
            state = TodayUiState.Ready(null, days, false, null, DayPart.Evening),
            onOpenNext = {},
            onCheckin = {},
            onGenerateWithoutCheckin = {},
            onOpenSettings = {},
            onRetry = {},
          )
        }
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertNoMidWordLineBreaks()
    compose.onNodeWithTag(EmptyStateTags.ROOT).assertIsDisplayed()
    compose.onNodeWithTag(EmptyStateTags.ICON, useUnmergedTree = true).assertIsDisplayed()
    compose.onNodeWithTag(TodayActionTags.PRIMARY).assertIsDisplayed()
    compose.onNodeWithTag(TodayActionTags.PRIMARY_ICON, useUnmergedTree = true).assertIsDisplayed()
  }

  private fun primaryLabelLayout(): TextLayoutResult {
    val node =
      compose
        .onNode(hasText(label(R.string.today_checkin_generate)), useUnmergedTree = true)
        .fetchSemanticsNode()
    val layouts = mutableListOf<TextLayoutResult>()
    assertTrue(
      "no text layout for the primary label",
      node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) == true,
    )
    return layouts.single()
  }

  private fun label(id: Int): String = context.getString(id)
}
