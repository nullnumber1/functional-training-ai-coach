package com.nullnumber1.aifit.features.history.detail

import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.history.DoseField
import com.nullnumber1.aifit.core.model.history.EditSource
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import java.time.LocalDateTime
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The dose and load change columns keep the touch target of their title button, but the title text
 * sits on the bottom edge of that target: the visible gap to the chips is one spacing token, not
 * the token plus the centring slack (#534).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class HistoryDetailEditLogSpacingTest {

  @get:Rule val compose = createComposeRule()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun `single line dose and load titles keep the chip gap in english`() =
    checkSingleLineGaps("Push-up")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun `single line dose and load titles keep the chip gap in russian`() =
    checkSingleLineGaps("Отжимание")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `single line dose and load titles keep the chip gap in english at double font`() =
    checkSingleLineGaps("Push-up")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `single line dose and load titles keep the chip gap in russian at double font`() =
    checkSingleLineGaps("Отжимание")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w320dp-h891dp-xxhdpi", fontScale = 2f)
  fun `a title wrapping past the touch target keeps the chip gap`() {
    show("Румынская становая тяга на одной ноге с гантелями")

    val nameTag = editNameTag(0, 0, EditNameSide.To)
    val layout = titleLayout(nameTag)
    assertTrue(layout.lineCount > 1, "the title must wrap: ${layout.lineCount} lines")
    val target = with(compose.density) { AppTheme.sizes.touchTarget.toPx() }
    assertTrue(
      layout.size.height > target,
      "the wrapped title must be taller than its touch target: ${layout.size.height} px",
    )
    assertChipGap(nameTag)
  }

  /** Both dose and load columns of one edit: a single-line title each. */
  private fun checkSingleLineGaps(title: String) {
    show(title)

    listOf(0, 1).forEach { change ->
      val nameTag = editNameTag(0, change, EditNameSide.To)
      assertEquals(1, titleLayout(nameTag).lineCount, "title $change must stay on one line")
      assertChipGap(nameTag)
    }
  }

  /**
   * The text bottom comes from the text node and its layout, the chip top from the chip node. Both
   * are read from the unclipped layout position: at double font the edit log lies below the visible
   * part of the screen, where bounds in root are clipped to the viewport edge.
   */
  private fun assertChipGap(nameTag: String) {
    val text = compose.onNodeWithTag(editTitleTag(nameTag), useUnmergedTree = true)
    val textNode = text.fetchSemanticsNode()
    val layout = titleLayout(nameTag)
    val textBottom = textNode.positionInRoot.y + layout.getLineBottom(layout.lineCount - 1)
    val chipTop =
      compose
        .onNodeWithTag(editValueTag(nameTag, EditNameSide.From), useUnmergedTree = true)
        .fetchSemanticsNode()
        .positionInRoot
        .y
    val expected = with(compose.density) { AppTheme.spacing.xs.toPx() }
    val gap = chipTop - textBottom
    assertTrue(
      abs(gap - expected) <= 1f,
      "title to chip gap is $gap px, expected the ${AppTheme.spacing.xs} token ($expected px)",
    )
  }

  private fun titleLayout(nameTag: String): TextLayoutResult {
    val node =
      compose.onNodeWithTag(editTitleTag(nameTag), useUnmergedTree = true).fetchSemanticsNode()
    val layouts = mutableListOf<TextLayoutResult>()
    val action = node.config[SemanticsActions.GetTextLayoutResult]
    assertTrue(action.action?.invoke(layouts) == true, "the title must report its text layout")
    return layouts.single()
  }

  private fun show(title: String) {
    val content =
      sampleDetailContent.copy(
        checkin = null,
        blocks = emptyList(),
        edits =
          listOf(
            EditUi(
              LocalDateTime.of(2026, 12, 28, 9, 12),
              EditSource.Manual,
              null,
              listOf(
                EditChangeUi.DoseChanged(title, DoseField.Sets, 3, 2),
                EditChangeUi.LoadChanged(
                  title,
                  Load(kg = 60.0, rpe = null, percent1rm = null),
                  Load(kg = 62.5, rpe = null, percent1rm = null),
                ),
              ),
            ),
          ),
        effort = null,
        howItWent = null,
      )
    compose.setContent { AppTheme { Surface { HistoryDetailScreen(content, onBack = {}) } } }
    compose.waitForIdle()
  }
}
