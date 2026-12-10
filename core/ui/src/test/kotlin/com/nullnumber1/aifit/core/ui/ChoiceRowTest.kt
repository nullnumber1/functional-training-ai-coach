package com.nullnumber1.aifit.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.ChoiceButtonGroupTags
import com.nullnumber1.aifit.core.ui.component.island.ChoiceRow
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ChoiceRowTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `choice row announces radio buttons in a selectable group`() {
    compose.setContent {
      AppTheme {
        ChoiceRow(
          headline = "Duration",
          options = listOf("30 min", "60 min"),
          selected = "60 min",
          optionLabel = { it },
          onSelect = {},
        )
      }
    }

    val radioButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
    compose
      .onNode(SemanticsMatcher.expectValue(SemanticsProperties.SelectableGroup, Unit))
      .assertExists()
    compose.onAllNodes(radioButton).assertCountEquals(2)
    compose.onNode(hasText("60 min") and radioButton).assertIsSelected()
    compose.onNode(hasText("30 min") and radioButton).assertIsNotSelected()
    compose
      .onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))
      .assertCountEquals(0)
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `frequency labels wrap inside their buttons at double font scale`() {
    val options = listOf("1 per week", "2 per week", "3 per week")
    setRow("Training frequency", options, "2 per week")

    assertFittingRow(options)
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `russian frequency labels wrap inside their buttons at double font scale`() {
    val options = listOf("1 раз в неделю", "2 раза в неделю", "3 раза в неделю")
    setRow("Частота тренировок", options, "2 раза в неделю")

    assertFittingRow(options)
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `equipment labels fit inside their buttons at double font scale`() {
    val options = listOf("Есть", "Нет", "Не проверено")
    setRow("Оборудование", options, "Есть")

    assertFittingRow(options)
  }

  /** The inventory sheet selects "not checked" by default, so its label also carries the check. */
  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `a checked long equipment label still fits at double font scale`() {
    val options = listOf("Есть", "Нет", "Не проверено")
    setRow("Оборудование", options, "Не проверено")

    assertFittingRow(options)
  }

  /** The checked label's last line must clear the rounded end of its pill at double font scale. */
  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `checked label clears the rounded pill edge at double font scale`() {
    val options = listOf("Есть", "Нет", "Не проверено")
    val label = "Не проверено"
    setRow("Оборудование", options, label)

    val radioButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
    val button = compose.onNode(hasText(label) and radioButton).fetchSemanticsNode()
    val text = compose.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode()
    val layout = textLayout(label)
    val last = layout.lineCount - 1
    val glyphRight = text.boundsInRoot.left + layout.getLineRight(last)
    // The cap curves in towards the bottom of the line, so the tightest gap is near the glyphs'
    // lower edge, just above the baseline, not at the line's centre.
    val glyphLowerEdgeY =
      text.boundsInRoot.top + layout.getLineBaseline(last) -
        with(compose.density) { AppTheme.spacing.xxs.toPx() }
    val pill = button.boundsInRoot
    val capRadius = pill.height / 2
    val capCenterX = pill.right - capRadius
    val capCenterY = (pill.top + pill.bottom) / 2
    // The connected trailing shape ends in a semicircle: its edge at the glyph's height is left
    // of the pill's rectangular bounds, so a box margin alone would hide the overlap.
    val capEdge =
      capCenterX +
        sqrt(
          capRadius * capRadius - (glyphLowerEdgeY - capCenterY) * (glyphLowerEdgeY - capCenterY),
        )
    val margin = capEdge - glyphRight
    val minMargin = with(compose.density) { AppTheme.spacing.s.toPx() }
    assertTrue(
      "checked label reaches the rounded pill edge: margin=$margin, required=$minMargin, " +
        "pill=$pill, glyphRight=$glyphRight, lowerEdgeY=$glyphLowerEdgeY, " +
        "lines=${layout.lineCount}",
      margin >= minMargin - CLIP_TOLERANCE,
    )
  }

  /** A short checked label keeps one line and its gap after the checkmark. */
  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun `short checked label keeps the gap after the checkmark`() {
    val options = listOf("1 per week", "2 per week", "3 per week")
    val label = "2 per week"
    setRow("Frequency", options, label)

    val check = compose.onNodeWithTag(ChoiceButtonGroupTags.CHECK, useUnmergedTree = true)
    val checkRight = check.fetchSemanticsNode().boundsInRoot.right
    val text = compose.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode()
    val gap = text.boundsInRoot.left - checkRight
    val minGap = with(compose.density) { AppTheme.spacing.xxs.toPx() }
    assertTrue("gap after the check is $gap, required $minGap", gap >= minGap - CLIP_TOLERANCE)
    assertEquals(1, textLayout(label).lineCount)
  }

  /** Shows the layout check really rejects the old single-line label at the same width. */
  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `negative control - a clipped single line fails the same layout check`() {
    compose.setContent {
      AppTheme {
        Surface {
          Box(Modifier.width(AppTheme.sizes.touchTarget)) {
            Text(
              text = "1 per week",
              style = MaterialTheme.typography.labelLarge,
              maxLines = 1,
              softWrap = false,
              overflow = TextOverflow.Clip,
            )
          }
        }
      }
    }

    val layout = textLayout("1 per week")
    assertTrue(
      "the old single-line label must overflow for the check to be meaningful",
      layout.hasVisualOverflow || layout.didOverflowWidth || layout.didOverflowHeight,
    )
  }

  private fun setRow(headline: String, options: List<String>, selected: String) {
    compose.setContent {
      AppTheme {
        Surface {
          ChoiceRow(
            headline = headline,
            options = options,
            selected = selected,
            optionLabel = { it },
            onSelect = {},
            // The settings sheet adds the same body padding before the island row.
            modifier = Modifier.padding(horizontal = AppTheme.spacing.l),
          )
        }
      }
    }
  }

  private fun assertFittingRow(options: List<String>) {
    val radioButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
    val screenWidth = compose.onRoot().fetchSemanticsNode().size.width.toFloat()
    val heights = mutableListOf<Float>()
    options.forEach { label ->
      val layout = textLayout(label)
      assertFalse("$label has visual overflow", layout.hasVisualOverflow)
      assertFalse("$label overflows width", layout.didOverflowWidth)
      assertFalse("$label overflows height", layout.didOverflowHeight)

      val text = compose.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode()
      val button = compose.onNode(hasText(label) and radioButton).fetchSemanticsNode()
      val bounds = text.boundsInRoot
      val buttonBounds = button.boundsInRoot
      assertTrue(
        "$label is outside its button horizontally: $bounds vs $buttonBounds",
        bounds.left >= buttonBounds.left - CLIP_TOLERANCE &&
          bounds.right <= buttonBounds.right + CLIP_TOLERANCE,
      )
      assertTrue(
        "$label is outside its button vertically: $bounds vs $buttonBounds",
        bounds.top >= buttonBounds.top - CLIP_TOLERANCE &&
          bounds.bottom <= buttonBounds.bottom + CLIP_TOLERANCE,
      )
      assertTrue(
        "$label is outside the screen: $buttonBounds",
        buttonBounds.left >= 0f && buttonBounds.right <= screenWidth,
      )
      heights.add(buttonBounds.height)
    }

    val minHeight = with(compose.density) { AppTheme.sizes.touchTarget.toPx() }
    heights.forEach { height ->
      assertTrue(
        "button is shorter than the touch target: $height < $minHeight",
        height >= minHeight - CLIP_TOLERANCE,
      )
    }
    assertEquals("buttons have different heights: $heights", 1, heights.distinct().size)
  }

  private fun textLayout(label: String): TextLayoutResult {
    val node = compose.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode()
    val action = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
    checkNotNull(action) { "$label has no GetTextLayoutResult action" }
    val layouts = mutableListOf<TextLayoutResult>()
    assertTrue("$label did not lay out", action(layouts))
    return layouts.first()
  }

  private companion object {
    const val CLIP_TOLERANCE = 1f
  }
}
