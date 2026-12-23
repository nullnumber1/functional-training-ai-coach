package com.nullnumber1.aifit.features.summary.acceptance

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.os.Bundle
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeProvider
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertEquals
import org.robolectric.Shadows.shadowOf

/**
 * What a screen reader gets from the text field that [field] matches, and the movements of the
 * cursor that TalkBack sends for its gestures. Create it before the screen is shown.
 */
internal class FieldReader(
  private val compose: ComposeContentTestRule,
  private val field: SemanticsMatcher,
) {
  init {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val manager = checkNotNull(context.getSystemService(AccessibilityManager::class.java))
    shadowOf(manager).setEnabledAccessibilityServiceList(listOf(AccessibilityServiceInfo()))
    shadowOf(manager).setEnabled(true)
  }

  /** Every text around the value: names, labels, units and errors, without the hidden ones. */
  fun texts(): List<String> {
    val node = compose.onNode(field, useUnmergedTree = true).fetchSemanticsNode()
    return compose.runOnIdle { spoken(node) }
  }

  /** Moves from both ends of the shown text and expects one character per movement. */
  fun assertCursorMovesThroughText() {
    val length = node().config[SemanticsProperties.EditableText].length
    check(length > STEPS) { "setup: a text of $length characters is too short" }

    assertCursors(AccessibilityNodeInfo.ACTION_NEXT_AT_MOVEMENT_GRANULARITY, 0, listOf(1, 2, 3))
    assertCursors(
      AccessibilityNodeInfo.ACTION_PREVIOUS_AT_MOVEMENT_GRANULARITY,
      length,
      listOf(length - 1, length - 2, length - 3),
    )
  }

  private fun assertCursors(direction: Int, from: Int, expected: List<Int>) {
    compose.onNode(field).performScrollTo()
    compose.onNode(field).performTextInputSelection(TextRange(from))
    compose.waitForIdle()
    assertEquals(TextRange(from), selection(), "setup: the cursor")
    val seen = expected.map {
      moveByCharacter(direction)
      selection()
    }
    assertEquals(expected.map { TextRange(it) }, seen, "positions of the cursor from $from")
  }

  private fun moveByCharacter(direction: Int) {
    val node = node()
    val arguments =
      Bundle().apply {
        putInt(
          AccessibilityNodeInfo.ACTION_ARGUMENT_MOVEMENT_GRANULARITY_INT,
          AccessibilityNodeInfo.MOVEMENT_GRANULARITY_CHARACTER,
        )
        putBoolean(AccessibilityNodeInfo.ACTION_ARGUMENT_EXTEND_SELECTION_BOOLEAN, false)
      }
    compose.runOnIdle { provider(node).performAction(node.id, direction, arguments) }
    compose.waitForIdle()
  }

  private fun node(): SemanticsNode = compose.onNode(field).fetchSemanticsNode()

  private fun selection(): TextRange = node().config[SemanticsProperties.TextSelectionRange]

  private fun spoken(node: SemanticsNode): List<String> {
    if (SemanticsProperties.HideFromAccessibility in node.config) return emptyList()
    val description = node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
    val text = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
    // A description replaces the text of its own node.
    return description.ifEmpty { text } + node.children.flatMap(::spoken)
  }

  private fun provider(node: SemanticsNode): AccessibilityNodeProvider =
    checkNotNull((node.root as ViewRootForTest).view.accessibilityNodeProvider) {
      "setup: the screen gives nothing to a screen reader"
    }

  private companion object {
    const val STEPS = 3
  }
}
