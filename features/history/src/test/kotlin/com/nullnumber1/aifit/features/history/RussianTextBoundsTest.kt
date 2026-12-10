package com.nullnumber1.aifit.features.history

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Every text node must stay inside the screen on both axes. Texts that carry a number must also fit
 * their own layout: a clipped chip is inside the screen but still loses its value.
 */
internal fun assertTextWithinBounds(rule: ComposeTestRule, vararg fullyVisible: String) {
  val screen = rule.onRoot().fetchSemanticsNode().boundsInRoot
  rule
    .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
    .fetchSemanticsNodes()
    .forEach { node ->
      val box = node.boundsInRoot
      if (box.bottom <= screen.top || box.top >= screen.bottom) return@forEach
      assertTrue(box.top >= screen.top - 1f, "text top clipped: $box")
      assertTrue(box.bottom <= screen.bottom + 1f, "text bottom clipped: $box")
      assertTrue(box.left >= screen.left - 1f, "text left clipped: $box")
      assertTrue(box.right <= screen.right + 1f, "text right clipped: $box")
    }
  fullyVisible.forEach { text ->
    val nodes = rule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes()
    assertTrue(nodes.isNotEmpty(), "expected visible text '$text' in the semantics tree")
    nodes.forEach { node ->
      val layouts = mutableListOf<TextLayoutResult>()
      if (node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) == true) {
        layouts.firstOrNull()?.let { layout ->
          assertFalse(
            layout.hasVisualOverflow,
            "text '$text' is clipped inside its own layout at double font",
          )
        }
      }
    }
  }
}

/** Proves the double-font clipping assertion is not vacuous. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
class RussianTextBoundsTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `long English line fails the clipped text check`() {
    compose.setContent {
      AppTheme {
        Box(Modifier.width(64.dp)) { Text(LONG_ENGLISH_LINE, maxLines = 1, softWrap = false) }
      }
    }
    val failure = runCatching {
      assertTextWithinBounds(compose, LONG_ENGLISH_LINE)
    }
      .exceptionOrNull()
    assertTrue(
      failure is AssertionError && "is clipped inside its own layout" in failure.message.orEmpty(),
      "a long English line must be caught as clipped text",
    )
  }

  private companion object {
    const val LONG_ENGLISH_LINE =
      "The workout and its logged results will be removed from history and from what the coach " +
        "sees, and this action can never be undone afterwards"
  }
}
