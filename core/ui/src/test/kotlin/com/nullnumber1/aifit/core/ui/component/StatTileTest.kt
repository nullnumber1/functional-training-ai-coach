package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A tile keeps its unit word whole; the row measures and reflows when a tile would not fit. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w360dp-h800dp-xxhdpi")
class StatTileTest {

  @get:Rule val compose = createComposeRule()

  private val spoken = listOf("45 min", "3 blocks", "9 exercises")
  private val units = listOf("min", "blocks", "exercises")

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `units are whole and tiles stack when a tile is wider than its share`() {
    render()

    units.forEach { unit ->
      val layout = unitLayout(unit)
      assertEquals("$unit wrapped", 1, layout.lineCount)
      assertFalse("$unit overflows", layout.hasVisualOverflow)
    }
    val tops = tileTops()
    assertTrue("expected a column, got $tops", tops[0] < tops[1] && tops[1] < tops[2])
  }

  @Test
  fun `tiles share one row when their natural widths fit`() {
    render()

    val tops = tileTops()
    assertEquals("expected a row, got $tops", tops[0], tops[1])
    assertEquals("expected a row, got $tops", tops[1], tops[2])
  }

  private fun render() {
    compose.setContent {
      AppTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
          StatTileRow(workoutStatParts(minutes = 45, blocks = 3, exercises = 9))
        }
      }
    }
  }

  private fun unitLayout(text: String): TextLayoutResult {
    val node = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
    val action = checkNotNull(node.config[SemanticsActions.GetTextLayoutResult])
    val layouts = mutableListOf<TextLayoutResult>()
    assertTrue(checkNotNull(action.action)(layouts))
    return checkNotNull(layouts.firstOrNull())
  }

  private fun tileTops(): List<Float> = spoken.map { phrase ->
    compose
      .onNodeWithContentDescription(phrase, useUnmergedTree = true)
      .fetchSemanticsNode()
      .boundsInRoot
      .top
  }
}
