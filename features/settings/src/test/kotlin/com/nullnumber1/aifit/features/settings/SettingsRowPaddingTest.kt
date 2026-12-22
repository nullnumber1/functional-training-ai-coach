package com.nullnumber1.aifit.features.settings

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.island.IslandSegmentKey
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The choice rows on Settings are island rows like their neighbours: the same vertical padding
 * above the headline and below the last control, and every choice keeps the touch target.
 *
 * The reference is the Import row: its supporting text wraps to several lines, so the ListItem
 * content fills the inner height and the padding can be read directly from the bounds. A short
 * two-line row is centred in the minimum list height instead, which adds slack on top of the
 * padding and would hide a real difference.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w360dp-h891dp-xxhdpi")
class SettingsRowPaddingTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `theme language and frequency rows keep the island vertical padding`() {
    render()

    assertSamePadding(R.string.settings_theme, R.string.settings_import)
    assertSamePadding(R.string.settings_language, R.string.settings_import)
    assertSamePadding(R.string.settings_frequency, R.string.settings_import)
  }

  @Test
  fun `choice controls in the three rows keep the touch target`() {
    render()

    val minimum = with(compose.density) { AppTheme.sizes.touchTarget.roundToPx() }
    listOf(R.string.settings_theme, R.string.settings_language, R.string.settings_frequency)
      .forEach { id ->
        val name = label(id)
        val choices =
          rowContaining(name)
            .descendants()
            .filter { it.config.getOrNull(SemanticsProperties.Role) != null }
            .toList()
        assertTrue("$name row has no choice control", choices.isNotEmpty())
        choices.forEach { choice ->
          assertTrue(
            "$name choice is ${choice.size.height}px tall, required $minimum",
            choice.size.height >= minimum,
          )
        }
      }
  }

  private fun render() {
    compose.setContent {
      AppTheme {
        Surface {
          NoOpSettingsContent(previewSettingsUiState, Modifier.fillMaxSize())
        }
      }
    }
    compose.waitForIdle()
  }

  private fun assertSamePadding(rowId: Int, neighbourId: Int) {
    val rowName = label(rowId)
    val neighbourName = label(neighbourId)
    val row = paddingOf(rowName)
    val neighbour = paddingOf(neighbourName)
    val tolerance = with(compose.density) { 1.dp.toPx() }
    assertEquals(
      "$rowName top padding ${row.top} differs from $neighbourName ${neighbour.top}",
      neighbour.top,
      row.top,
      tolerance,
    )
    assertEquals(
      "$rowName bottom padding ${row.bottom} differs from $neighbourName ${neighbour.bottom}",
      neighbour.bottom,
      row.bottom,
      tolerance,
    )
  }

  private fun paddingOf(text: String): Padding {
    val row = rowContaining(text)
    val rowBounds = row.unclippedBounds()
    val headlineBounds = textNode(text).unclippedBounds()
    val contentBottom = row.descendants().maxOf { it.unclippedBounds().bottom }
    return Padding(
      top = headlineBounds.top - rowBounds.top,
      bottom = rowBounds.bottom - contentBottom,
    )
  }

  private fun rowContaining(text: String): SemanticsNode {
    var node: SemanticsNode? = textNode(text)
    while (node != null && node.config.getOrNull(IslandSegmentKey) == null) {
      node = node.parent
    }
    return checkNotNull(node) { "\"$text\" is not inside an island row" }
  }

  private fun textNode(text: String): SemanticsNode =
    compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().first()

  private fun SemanticsNode.descendants(): Sequence<SemanticsNode> = sequence {
    children.forEach { child ->
      yield(child)
      yieldAll(child.descendants())
    }
  }

  private fun SemanticsNode.unclippedBounds(): Rect = Rect(positionInRoot, size.toSize())

  private fun label(id: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id)

  private data class Padding(val top: Float, val bottom: Float)
}
