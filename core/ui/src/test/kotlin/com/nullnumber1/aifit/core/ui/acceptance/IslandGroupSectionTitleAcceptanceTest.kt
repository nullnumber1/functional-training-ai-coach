package com.nullnumber1.aifit.core.ui.acceptance

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodes
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.SectionHeader
import com.nullnumber1.aifit.core.ui.component.island.IslandContentInset
import com.nullnumber1.aifit.core.ui.component.island.IslandGroup
import com.nullnumber1.aifit.core.ui.component.island.IslandRow
import com.nullnumber1.aifit.core.ui.testing.assertIslandContentInset
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * A titled island uses the shared section title: it starts at the island's own edge, reads as a
 * heading, and an untitled island keeps the layout it had.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class IslandGroupSectionTitleAcceptanceTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `a titled group starts its title at the island edge`() {
    compose.setContent {
      AppTheme {
        Surface(Modifier.fillMaxSize()) {
          IslandGroup(title = "Inventory") { row("item") { IslandRow(headline = "Barbell") } }
        }
      }
    }
    compose.waitForIdle()

    val title =
      compose.onNodeWithText("Inventory", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    val island = islandRowBounds()
    val tolerance = with(compose.density) { 1.dp.toPx() }
    assertTrue(
      "Title starts at ${title.left} while its island starts at ${island.left}",
      abs(title.left - island.left) <= tolerance,
    )
  }

  @Test
  fun `a titled group exposes its title as a heading`() {
    compose.setContent {
      AppTheme {
        Surface(Modifier.fillMaxSize()) {
          IslandGroup(title = "Inventory") { row("item") { IslandRow(headline = "Barbell") } }
        }
      }
    }
    compose.waitForIdle()

    val title = compose.onNodeWithText("Inventory", useUnmergedTree = true).fetchSemanticsNode()
    assertTrue("The title is not exposed as a heading", title.isHeading())
  }

  @Test
  fun `a titled group uses the shared section title style`() {
    compose.setContent {
      AppTheme {
        Surface(Modifier.fillMaxSize()) {
          Column {
            IslandGroup(title = "Group title") { row("item") { IslandRow(headline = "Barbell") } }
            SectionHeader("Reference title")
          }
        }
      }
    }
    compose.waitForIdle()

    assertEquals(fontSizeOf("Reference title"), fontSizeOf("Group title"))
  }

  @Test
  fun `an untitled group keeps its row at the group edge and its content inset`() {
    compose.setContent {
      AppTheme {
        Surface(Modifier.fillMaxSize()) {
          Box(Modifier.testTag("host")) {
            IslandGroup(title = null) { row("item") { IslandRow(headline = "Duration") } }
          }
        }
      }
    }
    compose.waitForIdle()

    val host = compose.onNodeWithTag("host").fetchSemanticsNode().boundsInRoot
    val island = islandRowBounds()
    val tolerance = with(compose.density) { 1.dp.toPx() }
    assertEquals(host.left, island.left, tolerance)
    compose.assertIslandContentInset()
  }

  private fun fontSizeOf(text: String): TextUnit {
    val layouts = mutableListOf<TextLayoutResult>()
    val action =
      compose
        .onNodeWithText(text, useUnmergedTree = true)
        .fetchSemanticsNode()
        .config[SemanticsActions.GetTextLayoutResult]
    check(action.action!!.invoke(layouts))
    return layouts.single().layoutInput.style.fontSize
  }

  private fun islandRowBounds() =
    compose
      .onAllNodes(
        SemanticsMatcher("island row") { it.config.getOrNull(IslandContentInset) != null },
        useUnmergedTree = true,
      )[0]
      .fetchSemanticsNode()
      .boundsInRoot
}

private fun SemanticsNode.isHeading(): Boolean =
  generateSequence(this) { it.parent }
    .any {
      it.config.getOrNull(SemanticsProperties.Heading) != null
    }
