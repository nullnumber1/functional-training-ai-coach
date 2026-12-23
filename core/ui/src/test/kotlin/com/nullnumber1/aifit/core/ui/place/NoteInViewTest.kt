package com.nullnumber1.aifit.core.ui.place

import android.os.Bundle
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.component.FormColumn
import com.nullnumber1.aifit.core.ui.component.keepCursorClearOfFades
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val VIEWPORT = "viewport"

/** The note field of the place editor inside a low scroll container. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class NoteInViewTest {
  @get:Rule val compose = createComposeRule()

  private val scroll = ScrollState(0)
  private var text by mutableStateOf(NOTE.take(249))
  private var viewportHeight by mutableStateOf(0.dp)
  private lateinit var hostView: View

  @Test
  fun `a counter that appears is scrolled into view with the line above it`() {
    show(viewportHeight = 200.dp)
    placeCursorAtEnd()

    typeLetter()

    assertEquals(250, text.length)
    val counter = counter().fetchSemanticsNode()
    assertEquals(counter.size.height.toFloat(), counter.boundsInRoot.height, 1f)
    assertCursorLineVisible()
  }

  @Test
  fun `without room for the counter only the line with the cursor is asked for`() {
    show(viewportHeight = 48.dp)
    placeCursorAtEnd()

    typeLetter()

    assertEquals(250, text.length)
    assertCursorLineVisible()
  }

  @Test
  fun `the field has the name of its label and the label is no stop of its own`() {
    show(viewportHeight = 250.dp)

    note().assertContentDescriptionEquals(LABEL)
    compose
      .onNodeWithTag(PlaceEditorTags.INVENTORY_NOTE_LABEL)
      .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.HideFromAccessibility))
  }

  @Test
  fun `a screen reader moves the cursor through the note and not through its name`() {
    show(viewportHeight = 800.dp)
    note().performTextInputSelection(TextRange(0))
    compose.waitForIdle()

    assertEquals(listOf(1, 2), List(2) { cursorAfterNextCharacter() })
  }

  /** The hint takes two lines here and covers everything below it. */
  @Test
  @Config(fontScale = 2f)
  fun `the name of the field stays in the accessibility tree in a large font`() {
    show(viewportHeight = 800.dp)

    val name = compose.onNode(hasContentDescription(LABEL), useUnmergedTree = true)
    // The note is higher than the screen here, and only a node on the screen can be covered.
    name.performScrollTo()
    compose.waitForIdle()
    val node = hostView.accessibilityNodeProvider.createAccessibilityNodeInfo(name.id())

    assertEquals(LABEL, node?.contentDescription?.toString())
  }

  /**
   * The counter is asked for together with the line only while both fit above the keyboard, so the
   * area changes and the cursor does not.
   */
  @Test
  fun `a keyboard without room for the counter does not turn a fling back`() {
    text = NOTE.take(275)
    show(viewportHeight = 400.dp)
    placeNoteAt(110.dp)
    tapNoteAndFling()
    val selection = selection()

    compose.runOnUiThread { viewportHeight = 150.dp }
    compose.mainClock.advanceTimeByFrame()
    composeWord()
    val positions =
      List(40) {
        compose.mainClock.advanceTimeByFrame()
        scroll.value
      }
    compose.mainClock.autoAdvance = true
    compose.waitForIdle()

    assertEquals(275, text.length, "setup: the text stays")
    assertEquals(selection, selection(), "setup: the cursor stays")
    assertEquals(positions.sortedDescending(), positions, "the screen turned back")
    assertTrue(scroll.value <= positions.last(), "the screen went back later")
    val firstLine = note().fetchSemanticsNode().positionInRoot.y + px(16.dp)
    assertTrue(firstLine > px(150.dp) - px(24.dp), "setup: the keyboard does not cover the line")
  }

  private fun placeNoteAt(top: Dp) {
    val delta = note().fetchSemanticsNode().positionInRoot.y - px(top)
    compose.runOnIdle { scroll.dispatchRawDelta(delta) }
    compose.waitForIdle()
    assertEquals(px(top), note().fetchSemanticsNode().positionInRoot.y, 1f, "setup: the place")
  }

  private fun tapNoteAndFling() {
    compose.mainClock.autoAdvance = false
    note().performTouchInput { click(Offset(28.dp.toPx(), 28.dp.toPx())) }
    val before = scroll.value
    compose.onNodeWithTag(VIEWPORT).performTouchInput {
      advanceEventTime(50)
      down(Offset(centerX, 1f))
      repeat(4) { moveBy(Offset(0f, 10.dp.toPx())) }
      up()
    }
    repeat(2) { compose.mainClock.advanceTimeByFrame() }
    assertTrue(scroll.value < before && scroll.isScrollInProgress, "setup: the form does not fling")
  }

  private fun composeWord() = compose.runOnUiThread {
    val connection =
      checkNotNull(hostView.onCreateInputConnection(EditorInfo())) { "setup: no input" }
    check(connection.setComposingRegion(0, 10)) { "setup: nothing is composed" }
  }

  private fun selection() =
    note().fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]

  private fun px(size: Dp): Float = with(compose.density) { size.toPx() }

  private fun cursorAfterNextCharacter(): Int {
    val byCharacter =
      Bundle().apply {
        putInt(
          AccessibilityNodeInfo.ACTION_ARGUMENT_MOVEMENT_GRANULARITY_INT,
          AccessibilityNodeInfo.MOVEMENT_GRANULARITY_CHARACTER,
        )
      }
    val field = note().id()
    compose.runOnIdle {
      hostView.accessibilityNodeProvider.performAction(
        field,
        AccessibilityNodeInfo.ACTION_NEXT_AT_MOVEMENT_GRANULARITY,
        byCharacter,
      )
    }
    compose.waitForIdle()
    return note().fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange].end
  }

  /** The accessibility tree has the ids of the semantics tree. */
  private fun SemanticsNodeInteraction.id(): Int = fetchSemanticsNode().id

  private fun show(viewportHeight: Dp) {
    this.viewportHeight = viewportHeight
    compose.setContent {
      hostView = LocalView.current
      AppTheme {
        Surface {
          FormColumn(
            Modifier.height(this@NoteInViewTest.viewportHeight)
              .fillMaxWidth()
              .testTag(VIEWPORT)
              .verticalScroll(scroll)
              .keepCursorClearOfFades(scroll),
          ) {
            PlaceEditorBody(
              draft =
                PlaceDraft(
                  id = "gym",
                  name = "Gym",
                  type = PlaceType.Gym,
                  weatherMatters = false,
                  inventoryNote = text,
                ),
              pool = emptyList(),
              onName = {},
              onNameDone = {},
              onType = {},
              onWeather = {},
              onAddEquipment = {},
              onRemoveItem = {},
              onItemStatus = { _, _ -> },
              onInventoryNote = { text = it },
              onInventoryNoteDone = {},
              onDelete = {},
              onSave = {},
              viewportHeight = { scroll.viewportSize },
            )
          }
        }
      }
    }
    compose.waitForIdle()
  }

  private fun placeCursorAtEnd() {
    note().performTextInputSelection(TextRange(text.length))
    compose.waitForIdle()
  }

  private fun typeLetter() {
    note().performTextInput(NOTE[text.length].toString())
    compose.waitForIdle()
  }

  private fun note() = compose.onNodeWithTag(PlaceEditorTags.INVENTORY_NOTE)

  private fun counter() = compose.onNodeWithText("250 characters of 300", useUnmergedTree = true)

  /** Without a label inside, the text starts at the padding of the outline. */
  private fun assertCursorLineVisible() {
    val layouts = mutableListOf<TextLayoutResult>()
    val field = note().fetchSemanticsNode()
    check(field.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) == true)
    val layout = layouts.single()
    val line = layout.getLineForOffset(text.length)
    val start = field.positionInRoot.y + with(compose.density) { 16.dp.toPx() }
    val viewport = compose.onNodeWithTag(VIEWPORT).fetchSemanticsNode().boundsInRoot
    val top = start + layout.getLineTop(line)
    val bottom = start + layout.getLineBottom(line)
    assertTrue(
      top >= viewport.top - 1f && bottom <= viewport.bottom + 1f,
      "the line $top..$bottom is outside $viewport",
    )
  }

  private companion object {
    const val LABEL = "Place and equipment notes"
    val NOTE = "kettlebell ".repeat(30)
  }
}
