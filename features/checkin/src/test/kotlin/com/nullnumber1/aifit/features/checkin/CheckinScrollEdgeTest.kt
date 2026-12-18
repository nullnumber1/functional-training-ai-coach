package com.nullnumber1.aifit.features.checkin

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.history.BodyArea
import com.nullnumber1.aifit.core.ui.component.FadedOverflow
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.math.abs
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Map #5: the check-in scroll fades into the background above the pinned action, the wrapped action
 * label stays centered, and the pinned area leaves the content most of the window.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h914dp-xxhdpi", fontScale = 2f)
class CheckinScrollEdgeTest {
  @get:Rule val compose = createComposeRule()

  private val context: Context = ApplicationProvider.getApplicationContext()

  @Test
  fun `scroll edge fades while sections are below and clears at the end`() {
    render()

    assertTrue(
      "the fade is missing while more sections are below",
      scrollNode().config.getOrNull(FadedOverflow) == true,
    )

    compose.onNodeWithTag(CheckinTags.SCROLL, useUnmergedTree = true).performSemanticsAction(
      SemanticsActions.ScrollBy,
    ) { action ->
      assertTrue("the scroll action was rejected", action.invoke(0f, 10_000f))
    }
    compose.waitForIdle()

    assertFalse(
      "the fade stays after scrolling to the end",
      scrollNode().config.getOrNull(FadedOverflow) == true,
    )
  }

  @Test
  fun `wrapped generate label centers its lines and breaks only between words`() {
    render()

    val layout = generateLabelLayout()
    assertTrue("the label did not wrap: ${layout.lineCount} line(s)", layout.lineCount >= 2)
    val tolerance = with(compose.density) { 1.dp.toPx() }
    for (line in 0 until layout.lineCount) {
      val left = layout.getLineLeft(line)
      val right = layout.size.width - layout.getLineRight(line)
      assertTrue(
        "line $line of the generate label is not centered: left $left, right $right",
        abs(left - right) <= tolerance,
      )
    }
    compose.assertNoMidWordLineBreaks()
  }

  @Test
  fun `pinned action stays within a quarter of the window`() {
    render()

    val pinned =
      compose.onNodeWithTag(CheckinTags.PINNED, useUnmergedTree = true).fetchSemanticsNode()
    val windowHeight = compose.onRoot().fetchSemanticsNode().size.height.toFloat()

    assertTrue(
      "pinned area takes ${pinned.boundsInRoot.height / windowHeight} of the window",
      pinned.boundsInRoot.height <= windowHeight * 0.25f,
    )
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h2000dp-xxhdpi")
  fun `content that reaches no edge has no fade`() {
    render()

    assertFalse(
      "the fade is applied although nothing scrolls",
      scrollNode().config.getOrNull(FadedOverflow) == true,
    )
  }

  private fun scrollNode(): SemanticsNode =
    compose.onNodeWithTag(CheckinTags.SCROLL, useUnmergedTree = true).fetchSemanticsNode()

  private fun generateLabelLayout(): TextLayoutResult {
    val node =
      compose
        .onNode(hasText(context.getString(R.string.checkin_generate)), useUnmergedTree = true)
        .fetchSemanticsNode()
    val layouts = mutableListOf<TextLayoutResult>()
    assertTrue(
      "no text layout for the generate label",
      node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) == true,
    )
    return layouts.single()
  }

  private fun render() {
    compose.setContent {
      AppTheme {
        Surface {
          CheckinScreen(
            state =
              CheckinUiState(
                minutes = CheckinUiState.LONG_MINUTES,
                energy = 4,
                soreAreas = setOf(BodyArea.LowerBack, BodyArea.Neck),
                note = "Rack is busy",
                withPartner = true,
              ),
            onMinutes = {},
            onEnergy = {},
            onToggleArea = {},
            onNote = {},
            onGenerate = {},
            onTogglePartner = {},
          )
        }
      }
    }
    compose.waitForIdle()
  }
}
