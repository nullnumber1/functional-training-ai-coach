package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Every planned dose keeps its number and its unit at fontScale 2 (DESIGN.md, ticket #233). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
class RunPlanDoseAtDoubleFontTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `english dose chips show the full phrase`() {
    render()
    assertWholeChip("1 min 30 s rest")
    assertWholeChip("8 reps")
    assertWholeChip("60 kg")
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `russian dose chips show the full phrase`() {
    render()
    assertWholeChip("1 мин 30 с отдыха")
    assertWholeChip("8 повторений")
    assertWholeChip("60 кг")
  }

  private fun assertWholeChip(text: String) {
    val chips = compose.onAllNodesWithText(text, useUnmergedTree = true)
    chips.assertCountEquals(3)
    chips.fetchSemanticsNodes().forEach { node ->
      val layouts = mutableListOf<TextLayoutResult>()
      val action = checkNotNull(node.config[SemanticsActions.GetTextLayoutResult].action)
      assertEquals(true, action(layouts))
      val layout = layouts.single()
      assertEquals(text, layout.layoutInput.text.toString())
      assertFalse(layout.hasVisualOverflow, "clipped dose chip: $text")
    }
  }

  private fun render() {
    compose.setContent {
      AppTheme {
        Surface {
          RunPlanList(
            listOf(
              sampleBlock().items[0].copy(item = sampleBlock().items[0].item.copy(restSec = 90)),
            ),
          )
        }
      }
    }
    compose.waitForIdle()
  }
}
