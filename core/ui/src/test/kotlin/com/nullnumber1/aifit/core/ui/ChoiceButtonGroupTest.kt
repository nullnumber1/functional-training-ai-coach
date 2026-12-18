package com.nullnumber1.aifit.core.ui

import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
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
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.ChoiceButtonGroup
import com.nullnumber1.aifit.core.ui.component.ChoiceButtonGroupTags
import com.nullnumber1.aifit.core.ui.component.breaksWord
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
  @Config(sdk = [35], qualifiers = "en-w320dp-h891dp-xxhdpi", fontScale = 2f)
  fun `wrapped check on its own line keeps the longest checked word whole`() {
    val first = "Физкультурно-оздоровительный"
    compose.setContent {
      AppTheme {
        Surface {
          ChoiceButtonGroup(
            options = listOf(first, "Cardiovascular Center", "Home"),
            selected = first,
            optionLabel = { it },
            onSelect = {},
            allowOverflow = false,
            wrapWhenCrowded = true,
            wrappedCheckOnOwnLine = true,
          )
        }
      }
    }

    val check =
      compose
        .onNodeWithTag(ChoiceButtonGroupTags.CHECK, useUnmergedTree = true)
        .fetchSemanticsNode()
    val text = compose.onNodeWithText(first, useUnmergedTree = true).fetchSemanticsNode()
    assertTrue(
      "the check is not above the label: ${check.boundsInRoot} vs ${text.boundsInRoot}",
      check.boundsInRoot.bottom <= text.boundsInRoot.top + 1f,
    )
    assertFalse("$first wraps inside a word", textLayout(first).breaksWord())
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
