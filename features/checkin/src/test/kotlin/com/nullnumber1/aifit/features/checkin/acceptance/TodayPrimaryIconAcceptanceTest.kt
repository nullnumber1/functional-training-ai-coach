package com.nullnumber1.aifit.features.checkin.acceptance

import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.testing.LayoutMatrix
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.checkin.today.DayPart
import com.nullnumber1.aifit.features.checkin.today.TodayActionTags
import com.nullnumber1.aifit.features.checkin.today.TodayScreen
import com.nullnumber1.aifit.features.checkin.today.TodayUiState
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val TODAY_LABEL_RU = "Указать состояние и составить"

/** Acceptance tests of #714: the icon of the main action of Today stays next to its label. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class TodayPrimaryIconAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private var window by mutableStateOf(LayoutMatrix(1f, "en", PHONE))
  private var checkins = 0

  @Test
  fun `the gap to the widest line is 8 to 12 dp in every window`() = forEveryWindow {
    group().assertGap("$window")
  }

  @Test
  fun `the icon and the label are centered as one group in every window`() = forEveryWindow {
    group().assertCentered("$window")
  }

  @Test
  fun `the icon is on the first line in every window`() = forEveryWindow {
    group().assertIconOnFirstLine("$window")
  }

  @Test
  fun `a label of one line keeps its icon`() {
    show()

    val group = group()
    assertEquals(1, group.lineCount, "setup: the label has one line")
    group.assertAll("$window")
  }

  @Test
  fun `the group holds when the label wraps and unwraps on the screen`() {
    show()

    listOf(2f to "ru", 1f to "en", 2f to "ru").forEach { (fontScale, locale) ->
      change(LayoutMatrix(fontScale, locale, NARROW))
      val group = group()
      assertEquals(fontScale > 1f, group.lineCount > 1, "setup: the lines in $window")
      group.assertAll("$window")
    }
  }

  @Test
  fun `a screen reader announces the button once`() {
    show()
    change(LayoutMatrix(2f, "ru", PHONE))

    val button = compose.onNode(hasTestTag(TodayActionTags.PRIMARY) and placed)
    val config = button.fetchSemanticsNode().config
    assertEquals(Role.Button, config[SemanticsProperties.Role])
    assertEquals(listOf(TODAY_LABEL_RU), config[SemanticsProperties.Text].map { it.text })
    assertNull(config.getOrNull(SemanticsProperties.ContentDescription))

    button.performClick()

    assertEquals(1, checkins)
  }

  private fun group(): IconLabelGroup =
    compose.iconLabelGroup(TodayActionTags.PRIMARY, TodayActionTags.PRIMARY_ICON)

  private fun forEveryWindow(check: () -> Unit) {
    show()
    var wrapped = 0
    for (locale in listOf("en", "ru")) {
      for (fontScale in listOf(1f, 2f)) {
        for (width in listOf(PHONE, NARROW)) {
          change(LayoutMatrix(fontScale, locale, width))
          if (group().lineCount > 1) wrapped++
          check()
        }
      }
    }
    assertTrue(wrapped > 0, "setup: no label wraps")
  }

  private fun change(next: LayoutMatrix) {
    compose.runOnIdle { window = next }
    compose.waitForIdle()
  }

  private fun show() {
    val today = TodayUiState.Ready(null, 5, false, null, DayPart.Evening, false)
    compose.setContent {
      window.Content {
        AppTheme {
          Surface {
            TodayScreen(
              state = today,
              onOpenNext = {},
              onCheckin = { checkins++ },
              onGenerateWithoutCheckin = {},
              onOpenSettings = {},
              onRetry = {},
            )
          }
        }
      }
    }
    compose.waitForIdle()
  }

  private companion object {
    const val PHONE = 411
    const val NARROW = 360
    val placed = SemanticsMatcher("is placed") { it.layoutInfo.isPlaced }
  }
}
