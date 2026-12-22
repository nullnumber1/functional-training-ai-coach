package com.nullnumber1.aifit.features.catalog.acceptance

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.os.Bundle
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeProvider
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextRange
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private const val SEARCH_RU = "ru-w411dp-h891dp-xxhdpi"
private const val NEXT = AccessibilityNodeInfo.ACTION_NEXT_AT_MOVEMENT_GRANULARITY
private const val PREVIOUS = AccessibilityNodeInfo.ACTION_PREVIOUS_AT_MOVEMENT_GRANULARITY
private const val CHARACTER = AccessibilityNodeInfo.MOVEMENT_GRANULARITY_CHARACTER
private const val WORD = AccessibilityNodeInfo.MOVEMENT_GRANULARITY_WORD

/**
 * Acceptance tests of #729: a screen reader moves the cursor through the text of the search. The
 * movements are the accessibility actions that TalkBack sends for its gestures.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SearchCursorAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val process by lazy { CatalogProcess(compose) }

  @Before
  fun startScreenReader() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val manager = checkNotNull(context.getSystemService(AccessibilityManager::class.java))
    shadowOf(manager).setEnabledAccessibilityServiceList(listOf(AccessibilityServiceInfo()))
    shadowOf(manager).setEnabled(true)
  }

  @Test fun `the cursor moves through the search by characters`() = assertCharacters("squat hold")

  @Test
  @Config(qualifiers = SEARCH_RU)
  fun `the cursor moves through a Russian search by characters`() = assertCharacters("присед пауза")

  @Test
  fun `the cursor moves through the search by words`() {
    search("squat hold")

    assertCursors(NEXT, WORD, from = 0, 5, 10)
    assertCursors(PREVIOUS, WORD, from = 10, 6, 0)
  }

  @Test
  fun `a selection grows while the cursor moves`() {
    search("squat hold")
    placeCursor(1)

    move(NEXT, CHARACTER, extend = true)
    assertEquals(TextRange(1, 2), selection(), "after one character")
    move(NEXT, CHARACTER, extend = true)
    assertEquals(TextRange(1, 3), selection(), "after two characters")
  }

  @Test
  fun `the focused search offers movement by lines`() {
    search("squat hold")
    placeCursor(0)
    process.field().assertIsFocused()

    val offered = checkNotNull(info(fieldNode())) { "setup: no field" }.movementGranularities

    assertTrue(offered and CHARACTER != 0, "setup: no movement by characters in $offered")
    val line = AccessibilityNodeInfo.MOVEMENT_GRANULARITY_LINE
    assertTrue(offered and line != 0, "no movement by lines in $offered")
  }

  @Test fun `the search has one name, empty and filled`() = assertNamed("Search exercises")

  @Test
  @Config(qualifiers = SEARCH_RU)
  fun `the Russian search has one name, empty and filled`() = assertNamed("Поиск упражнений")

  @Test
  fun `the cursor moves through the search kept under an exercise card`() {
    search("squat hold")
    process.openCard()
    process.closeCard()
    assertEquals("squat hold", process.fieldText(), "setup: the kept text")

    assertCursors(NEXT, CHARACTER, from = 0, 1, 2, 3)
  }

  @Test
  fun `the cursor moves through the search restored after process death`() {
    search("squat hold")
    process.kill()
    assertEquals("squat hold", process.fieldText(), "setup: the restored text")

    assertCursors(NEXT, CHARACTER, from = 0, 1, 2, 3)
  }

  @Test
  fun `the cursor moves through a shorter text that replaced the search`() {
    search("squat hold")
    placeCursor(10)

    process.field().performTextReplacement("row")
    compose.waitForIdle()

    assertCursors(PREVIOUS, CHARACTER, from = 3, 2, 1, 0)
  }

  @Test
  fun `a movement in a cleared search leaves the cursor where it is`() {
    search("squat hold")
    placeCursor(10)
    process.field().performTextReplacement("")
    compose.waitForIdle()

    listOf(NEXT, PREVIOUS).forEach { direction ->
      move(direction, CHARACTER)
      assertEquals(TextRange.Zero, selection())
    }
    assertEquals("", process.fieldText())
  }

  private fun assertCharacters(text: String) {
    search(text)

    assertCursors(NEXT, CHARACTER, from = 0, 1, 2, 3)
    val end = text.length
    assertCursors(PREVIOUS, CHARACTER, from = end, end - 1, end - 2, end - 3)
  }

  /** Merged, the field has the name once, and a node with a size gives it to the screen reader. */
  private fun assertNamed(name: String) {
    process.open()
    listOf("", "squat hold").forEach { text ->
      process.field().performTextReplacement(text)
      compose.waitForIdle()

      val merged = fieldNode().config[SemanticsProperties.ContentDescription]
      assertEquals(listOf(name), merged, "names of the field with '$text'")
      val named =
        compose
          .onAllNodes(hasContentDescription(name), useUnmergedTree = true)
          .fetchSemanticsNodes()
      assertTrue(
        named.any { !it.boundsInRoot.isEmpty && info(it) != null },
        "the name of the field with '$text' is out of reach",
      )
    }
  }

  private fun search(text: String) {
    process.open()
    process.field().performTextInput(text)
    compose.waitForIdle()
    assertEquals(text, process.fieldText(), "setup: the search text")
  }

  /** Repeats the movement once for every expected position. */
  private fun assertCursors(direction: Int, step: Int, from: Int, vararg expected: Int) {
    placeCursor(from)
    val seen = expected.map {
      move(direction, step)
      selection()
    }
    assertEquals(expected.map { TextRange(it) }, seen, "positions of the cursor from $from")
  }

  private fun placeCursor(position: Int) {
    process.field().performTextInputSelection(TextRange(position))
    compose.waitForIdle()
    assertEquals(TextRange(position), selection(), "setup: the cursor")
  }

  private fun move(direction: Int, step: Int, extend: Boolean = false) {
    val node = fieldNode()
    val arguments =
      Bundle().apply {
        putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_MOVEMENT_GRANULARITY_INT, step)
        putBoolean(AccessibilityNodeInfo.ACTION_ARGUMENT_EXTEND_SELECTION_BOOLEAN, extend)
      }
    compose.runOnIdle { provider(node).performAction(node.id, direction, arguments) }
    compose.waitForIdle()
  }

  private fun selection(): TextRange = fieldNode().config[SemanticsProperties.TextSelectionRange]

  private fun fieldNode(): SemanticsNode = process.field().fetchSemanticsNode()

  private fun info(node: SemanticsNode): AccessibilityNodeInfo? = compose.runOnIdle {
    provider(node).createAccessibilityNodeInfo(node.id)
  }

  private fun provider(node: SemanticsNode): AccessibilityNodeProvider =
    checkNotNull((node.root as ViewRootForTest).view.accessibilityNodeProvider) {
      "setup: the screen gives nothing to a screen reader"
    }
}
