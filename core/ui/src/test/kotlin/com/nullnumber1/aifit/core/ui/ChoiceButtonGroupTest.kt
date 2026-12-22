package com.nullnumber1.aifit.core.ui

import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.ChoiceButtonGroup
import com.nullnumber1.aifit.core.ui.component.ChoiceButtonGroupTags
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ChoiceButtonGroupTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `tapping the checked option reports deselection`() {
    val selection = mutableStateOf<String?>("Easy")
    val events = mutableListOf<String>()
    compose.setContent {
      AppTheme {
        Surface {
          ChoiceButtonGroup(
            options = listOf("Easy", "OK", "Hard"),
            selected = selection.value,
            optionLabel = { it },
            onSelect = {
              selection.value = it
              events += "select:$it"
            },
            onDeselect = {
              selection.value = null
              events += "clear"
            },
          )
        }
      }
    }

    compose.onNodeWithText("Easy").performClick()

    assertEquals(listOf("clear"), events)
    assertEquals(null, selection.value)
  }

  @Test
  fun `overflowed options are selectable from the menu at double font scale`() {
    val options = listOf("Warm-up", "Strength", "Metcon", "Mobility", "Recovery")
    val selection = mutableStateOf<String?>(null)
    compose.setContent {
      val density = LocalDensity.current.density
      CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 2f)) {
        AppTheme {
          Surface {
            ChoiceButtonGroup(
              options = options,
              selected = selection.value,
              optionLabel = { it },
              onSelect = { selection.value = it },
              onDeselect = { selection.value = null },
            )
          }
        }
      }
    }

    val inMenu = hasText("Recovery") and hasAnyAncestor(isPopup())
    compose.onNodeWithText("Recovery").assertIsNotDisplayed()
    compose.onNodeWithContentDescription(MORE_OPTIONS).performClick()
    compose.onNode(inMenu).performClick()

    assertEquals("Recovery", selection.value)
    compose.onNode(inMenu).assertDoesNotExist()
  }

  @Test
  fun `labels that fit share the width without an overflow menu`() {
    val options = listOf("Easy", "OK", "Hard")
    compose.setContent {
      AppTheme {
        Surface {
          ChoiceButtonGroup(options = options, selected = null, optionLabel = { it }, onSelect = {})
        }
      }
    }

    options.forEach { compose.onNodeWithText(it).assertIsDisplayed() }
    compose.onNodeWithContentDescription(MORE_OPTIONS).assertIsNotDisplayed()
  }

  @Test
  fun `a group that fits has no touch target finding`() {
    compose.setContent {
      AppTheme {
        Surface {
          ChoiceButtonGroup(
            options = listOf("Easy", "OK", "Hard"),
            selected = null,
            optionLabel = { it },
            onSelect = {},
          )
        }
      }
    }

    // The unshown overflow indicator is composed with no layout area; it must not be reported
    // as a small clickable.
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun `a shown overflow indicator keeps the touch target`() {
    compose.setContent {
      AppTheme {
        Surface {
          ChoiceButtonGroup(
            options = listOf("Warm-up", "Strength", "Metcon", "Mobility", "Recovery"),
            selected = null,
            optionLabel = { it },
            onSelect = {},
            modifier = Modifier.width(160.dp),
          )
        }
      }
    }

    compose.onNodeWithContentDescription(MORE_OPTIONS).assertIsDisplayed()
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun `an option moved into the overflow menu is reachable from the menu`() {
    compose.setContent {
      AppTheme {
        Surface {
          ChoiceButtonGroup(
            options = listOf("Warm-up", "Strength", "Metcon", "Mobility", "Recovery"),
            selected = null,
            optionLabel = { it },
            onSelect = {},
            modifier = Modifier.width(160.dp),
          )
        }
      }
    }

    // The layout check skips the keyed empty slot of this option, so the option must stay
    // reachable through the menu instead of only vanishing from the row.
    compose.onNodeWithText("Recovery").assertIsNotDisplayed()
    compose.onNodeWithContentDescription(MORE_OPTIONS).performClick()
    compose.onNode(hasText("Recovery") and hasAnyAncestor(isPopup())).assertIsDisplayed()
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w320dp-h891dp-xxhdpi", fontScale = 2f)
  fun `crowded inline options stack vertically instead of breaking short words`() {
    val firstPlace = "Cardiovascular Hall"
    val selection = mutableStateOf(firstPlace)
    compose.setContent {
      AppTheme {
        Surface {
          ChoiceButtonGroup(
            options = listOf(firstPlace, "Riverside Park", "Home"),
            selected = selection.value,
            optionLabel = { it },
            onSelect = { selection.value = it },
            allowOverflow = false,
            stackWhenCrowded = true,
          )
        }
      }
    }

    compose.assertLayoutInvariants(compose.onRoot())
    val first = compose.onNodeWithText(firstPlace).fetchSemanticsNode().boundsInRoot
    val last = compose.onNodeWithText("Home").fetchSemanticsNode().boundsInRoot
    assertTrue("expected stacked buttons: first=$first last=$last", last.top >= first.bottom)

    compose.onNodeWithText("Home").performClick()
    assertEquals("Home", selection.value)
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `wrapped check on its own line leaves the label the full button width`() {
    val first = "Физкультурно-оздоровительный комплекс Заречье"
    compose.setContent {
      AppTheme {
        Surface {
          ChoiceButtonGroup(
            options = listOf(first, "Cardiovascular Center", "Home"),
            selected = first,
            optionLabel = { it },
            onSelect = {},
            modifier = Modifier.width(250.dp),
            allowOverflow = false,
            wrapWhenCrowded = true,
            wrappedCheckOnOwnLine = true,
          )
        }
      }
    }

    val button = compose.onNodeWithText(first).fetchSemanticsNode()
    val text = compose.onNodeWithText(first, useUnmergedTree = true).fetchSemanticsNode()
    val layout = textLayout(first)
    assertTrue("the label must wrap in the wrapped case: ${layout.lineCount}", layout.lineCount > 1)
    val check =
      compose
        .onNodeWithTag(ChoiceButtonGroupTags.CHECK, useUnmergedTree = true)
        .fetchSemanticsNode()
    val contentWidth =
      button.boundsInRoot.width - with(compose.density) { 2 * AppTheme.spacing.s.toPx() }
    assertTrue(
      "the label does not get the full content width: ${text.boundsInRoot.width} vs $contentWidth",
      text.boundsInRoot.width >= contentWidth - 1f,
    )
    assertTrue(
      "the check is not above the label: ${check.boundsInRoot} vs ${text.boundsInRoot}",
      check.boundsInRoot.bottom <= text.boundsInRoot.top + 1f,
    )
  }

  @Test
  fun `a selected inline-only label that wraps is centered`() {
    val label = "3 per week"
    compose.setContent {
      AppTheme {
        Surface {
          ChoiceButtonGroup(
            options = listOf(label),
            selected = label,
            optionLabel = { it },
            onSelect = {},
            onDeselect = {},
            allowOverflow = false,
            modifier = Modifier.width(80.dp),
          )
        }
      }
    }

    assertTouchTarget(label)
    assertWrappedLinesCentered(label)
  }

  @Test
  fun `a wrapped flow label is centered`() {
    val label = "3 per week"
    compose.setContent {
      AppTheme {
        Surface {
          ChoiceButtonGroup(
            options = listOf(label, "Other"),
            selected = label,
            optionLabel = { it },
            onSelect = {},
            allowOverflow = false,
            wrapWhenCrowded = true,
            modifier = Modifier.width(80.dp),
          )
        }
      }
    }

    assertTouchTarget(label)
    assertWrappedLinesCentered(label)
  }

  private fun assertTouchTarget(label: String) {
    val min = with(compose.density) { AppTheme.sizes.touchTarget.roundToPx() }
    val button = compose.onNodeWithText(label).fetchSemanticsNode()
    assertTrue("touch target is ${button.size.height}px, required $min", button.size.height >= min)
  }

  private fun assertWrappedLinesCentered(label: String) {
    val layout = textLayout(label)
    assertTrue("the label must wrap: ${layout.lineCount}", layout.lineCount > 1)
    val tolerance = with(compose.density) { 1.dp.toPx() }
    repeat(layout.lineCount) { line ->
      val left = layout.getLineLeft(line)
      val right = layout.size.width - layout.getLineRight(line)
      assertEquals("line $line is not centered: left=$left right=$right", left, right, tolerance)
    }
  }

  @Test
  fun `a checked label that fits keeps the check beside it`() =
    assertCheckBesideShortLabel(width = 120.dp)

  /**
   * At double font scale the one-line row is 48 dp and the old check-above layout is 64 dp, so the
   * height assertion guards on its own there; at font scale 1 both layouts are clamped to the touch
   * target and the check position is the guard.
   */
  @Test
  @Config(fontScale = 2f)
  fun `a checked label that fits keeps the check beside it at double font scale`() =
    assertCheckBesideShortLabel(width = 200.dp)

  private fun assertCheckBesideShortLabel(width: Dp) {
    val selected = "Home"
    compose.setContent {
      AppTheme {
        Surface {
          ChoiceButtonGroup(
            options = listOf(selected, "Riverside Community Sports Center", "Gym"),
            selected = selected,
            optionLabel = { it },
            onSelect = {},
            modifier = Modifier.width(width),
            allowOverflow = false,
            wrapWhenCrowded = true,
            wrappedCheckOnOwnLine = true,
          )
        }
      }
    }

    val optionTops =
      listOf(selected, "Riverside Community Sports Center", "Gym")
        .map { compose.onNodeWithText(it).fetchSemanticsNode().boundsInRoot.top }
        .distinct()
    assertTrue("the options did not wrap onto several lines: $optionTops", optionTops.size > 1)

    val checked = compose.onNodeWithText(selected).fetchSemanticsNode().boundsInRoot
    val neighbour = compose.onNodeWithText("Gym").fetchSemanticsNode().boundsInRoot
    assertEquals(
      "the checked button is taller than an unchecked one: $checked vs $neighbour",
      neighbour.height,
      checked.height,
      1f,
    )

    val label = compose.onNodeWithText(selected, useUnmergedTree = true).fetchSemanticsNode()
    val layout = textLayout(selected)
    val firstLineTop = label.boundsInRoot.top + layout.getLineTop(0)
    val firstLineBottom = label.boundsInRoot.top + layout.getLineBottom(0)
    val check =
      compose
        .onNodeWithTag(ChoiceButtonGroupTags.CHECK, useUnmergedTree = true)
        .fetchSemanticsNode()
    val checkBounds = check.boundsInRoot
    assertTrue(
      "the check center ${checkBounds.center.y} is outside the first label line " +
        "$firstLineTop..$firstLineBottom",
      checkBounds.center.y in firstLineTop..firstLineBottom,
    )
    assertTrue(
      "the check is not before the label: $checkBounds vs ${label.boundsInRoot}",
      checkBounds.right <= label.boundsInRoot.left + 1f,
    )
  }

  private fun textLayout(label: String): TextLayoutResult {
    val node = compose.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode()
    val action = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
    checkNotNull(action) { "$label has no GetTextLayoutResult action" }
    val layouts = mutableListOf<TextLayoutResult>()
    assertTrue("$label did not lay out", action(layouts))
    return layouts.single()
  }

  private companion object {
    const val MORE_OPTIONS = "More options"
  }
}
