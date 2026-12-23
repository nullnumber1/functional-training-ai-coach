package com.nullnumber1.aifit.features.settings.acceptance

import android.app.Activity
import android.content.Context
import android.view.View
import android.view.inspector.WindowInspector
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.INVENTORY_NOTE_MAX_LENGTH
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.R as CoreUiR
import com.nullnumber1.aifit.core.ui.place.PlaceDraft
import com.nullnumber1.aifit.core.ui.place.PlaceEditorTags
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.settings.sheet.PlaceSheet
import com.nullnumber1.aifit.features.settings.vm.SettingsEvent
import kotlin.math.max
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowViewRootImpl

/** The label may leave the semantics tree, so the tag is the second way to find it. */
private const val LABEL_TAG = "place-sheet-inventory-note-label"
private const val OPEN_MS = 2_000L
private const val SETTLE_MS = 600L

/** The line of the note that is tapped. */
internal enum class PlaceNoteLine {
  First,
  Middle,
  Last,
}

/**
 * The note field in the place sheet. Robolectric has no keyboard of its own, so the keyboard is an
 * inset of every window, and the clock is moved by hand to hold the sheet still.
 */
internal class PlaceNoteFieldStage(private val compose: ComposeContentTestRule) {
  private var draft by mutableStateOf(place)
  private var keyboardPx = 0
  private lateinit var hostView: View
  private val context: Context = ApplicationProvider.getApplicationContext()
  private val label = context.getString(CoreUiR.string.place_editor_inventory_note)

  val text: String
    get() = draft.inventoryNote

  /** How far the form is scrolled. */
  val scrolled: Float
    get() = form().fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

  fun open(note: String) {
    draft = place.copy(inventoryNote = note)
    compose.mainClock.autoAdvance = false
    compose.setContent {
      hostView = LocalView.current
      AppTheme { Surface { Host() } }
    }
    settle(OPEN_MS)
    focusSheetWindow()
  }

  /**
   * A field asks for its cursor only in a focused window. A phone gives the focus to the sheet;
   * Robolectric gives it to the activity alone.
   */
  private fun focusSheetWindow() {
    compose.runOnIdle {
      val sheet = WindowInspector.getGlobalWindowViews().last().rootView
      Shadow.extract<ShadowViewRootImpl>(sheet.parent).callWindowFocusChanged(true)
    }
    settle()
    val sheet = WindowInspector.getGlobalWindowViews().last().rootView
    assertTrue(sheet !== hostView.rootView, "setup: the sheet has a window of its own")
    assertTrue(sheet.hasWindowFocus(), "setup: the window of the sheet has the focus")
  }

  /** The note changes without the user, so the field keeps no focus. */
  fun replaceNote(note: String) {
    compose.runOnIdle { draft = draft.copy(inventoryNote = note) }
    settle()
  }

  @Composable
  private fun Host() {
    PlaceSheet(
      draft = draft,
      canDelete = true,
      showDelete = true,
      pool = emptyList(),
      onEvent = {
        if (it is SettingsEvent.PlaceInventoryNote) draft = draft.copy(inventoryNote = it.value)
      },
      onDismiss = {},
    )
  }

  /** A tap on [line], which opens the keyboard. */
  fun tap(line: PlaceNoteLine, keyboard: Dp) {
    val lines = layout().lineCount
    assertTrue(lines >= PlaceNoteLine.entries.size, "setup: the note has $lines lines")
    val index =
      when (line) {
        PlaceNoteLine.First -> 0
        PlaceNoteLine.Middle -> lines / 2
        PlaceNoteLine.Last -> lines - 1
      }
    scrollTo(lineInRoot(index).center.y)
    val target = lineInRoot(index)
    // The end of the last line is the end of the note.
    val x = if (line == PlaceNoteLine.Last) target.right + px(4.dp) else target.center.x
    assertTrue(target.center.y in viewport().run { top..bottom }, "setup: the line is hidden")
    noteRoot().performTouchInput { click(Offset(x, target.center.y)) }
    settle()
    note().assertIsFocused()
    assertEquals(index, layout().getLineForOffset(cursor()), "setup: the line of the cursor")

    showKeyboard(keyboard)
  }

  /** Opens a note of [length] letters and puts the cursor at its end, over the keyboard. */
  fun openAtEnd(length: Int, keyboard: Dp) {
    open(letters(length))
    tap(PlaceNoteLine.Last, keyboard)
    assertEquals(length, cursor(), "setup: the cursor is at the end")
  }

  fun hideKeyboard() = showKeyboard(0.dp)

  /** Types the next letter at the cursor. */
  fun typeLetter() {
    note().performTextInput(letters(text.length + 1).takeLast(1))
    settle()
  }

  /** The cursor stays at the end. */
  fun deleteLetter() {
    note().performTextReplacement(text.dropLast(1))
    settle()
    assertEquals(text.length, cursor(), "setup: the cursor is at the end")
  }

  fun clearNote() {
    note().performTextReplacement("")
    settle()
  }

  fun typeNote(typed: String) {
    note().performTextInput(typed)
    settle()
  }

  fun assertCursorLineVisible() {
    val line = cursorInRoot()
    val visible = viewport()
    assertTrue(
      line.top >= visible.top - 1f && line.bottom <= visible.bottom + 1f,
      "${text.length} letters: the cursor line $line is cut, visible: $visible",
    )
    assertTrue(
      line.bottom <= keyboardTop() + 1f,
      "${text.length} letters: the cursor line $line is under the keyboard ${keyboardTop()}",
    )
  }

  fun assertCounterVisible() {
    val found = compose.onAllNodes(hasText(counter()), useUnmergedTree = true)
    val node = assertNotNull(found.fetchSemanticsNodes().singleOrNull(), "no ${counter()}")
    assertWhole(node, counter())
  }

  fun assertNoCounter() {
    val found = compose.onAllNodes(hasText(counter()), useUnmergedTree = true)
    assertEquals(0, found.fetchSemanticsNodes().size, "${counter()} far from the limit")
  }

  /** The main action of the form can be reached without closing the keyboard. */
  fun assertActionAboveKeyboard() {
    val save = compose.onNodeWithTag(PlaceEditorTags.SAVE)
    scrollTo(save.fetchSemanticsNode().whole().center.y)
    assertWhole(save.fetchSemanticsNode(), "Save")
    note().assertIsFocused()
  }

  /** The label is above the outline of the field and clear of the equipment above it. */
  fun assertLabelAboveField() {
    val label = labelNode().whole()
    val field = note().fetchSemanticsNode().whole()
    val equipment = equipment()
    val gap = px(8.dp)
    assertTrue(label.bottom <= field.top, "the label $label overlaps the field $field")
    assertEquals(gap, field.top - label.bottom, 1f, "the gap between the label and the field")
    assertEquals(field.left, label.left, 1f, "the start of the label")
    assertTrue(label.right <= field.right + 1f, "the label $label is wider than $field")
    assertTrue(
      label.top - equipment.bottom >= gap - 1f,
      "the label $label is too close to the equipment $equipment",
    )
  }

  /** Where the label is under the equipment list; scrolling does not change it. */
  fun labelPlace(): Rect {
    val equipment = equipment()
    return labelNode().whole().translate(-equipment.left, -equipment.bottom)
  }

  /** A screen reader stops at the nodes of the merged tree. */
  fun assertFieldNamedOnce() {
    val everything = SemanticsMatcher("every node") { true }
    val named =
      compose.onAllNodes(everything).fetchSemanticsNodes().filter { it.spokenLabels() > 0 }
    assertEquals(1, note().fetchSemanticsNode().spokenLabels(), "the label in the field's name")
    assertEquals(1, named.size, "nodes that say the label")
  }

  private fun SemanticsNode.spokenLabels(): Int {
    if (SemanticsProperties.HideFromAccessibility in config) return 0
    val texts = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
    val descriptions = config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
    return (texts + descriptions).count { label in it }
  }

  private fun note(): SemanticsNodeInteraction =
    compose.onNodeWithTag(PlaceEditorTags.INVENTORY_NOTE)

  private fun noteRoot(): SemanticsNodeInteraction = compose.onNode(isRoot() and holdsNote)

  private fun form(): SemanticsNodeInteraction =
    compose.onAllNodes(hasScrollAction() and holdsNote).onLast()

  private fun viewport(): Rect = form().fetchSemanticsNode().boundsInRoot

  /** The last row of the equipment list. */
  private fun equipment(): Rect =
    compose.onNodeWithTag(PlaceEditorTags.ADD_EQUIPMENT).fetchSemanticsNode().whole()

  private fun labelNode(): SemanticsNode {
    val isLabel = hasText(label) or hasTestTag(LABEL_TAG)
    val nodes =
      compose
        .onAllNodes(isLabel and !hasTestTag(PlaceEditorTags.INVENTORY_NOTE), useUnmergedTree = true)
        .fetchSemanticsNodes()
    return assertNotNull(nodes.singleOrNull(), "the label is found ${nodes.size} times")
  }

  private fun layout(): TextLayoutResult {
    val layouts = mutableListOf<TextLayoutResult>()
    val action = note().fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action
    assertEquals(true, action?.invoke(layouts), "setup: the note is laid out")
    return layouts.single()
  }

  private fun cursor(): Int {
    val config = note().fetchSemanticsNode().config
    val selection = config.getOrNull(SemanticsProperties.TextSelectionRange)
    return checkNotNull(selection) { "setup: the note has no cursor" }.end
  }

  private fun lineInRoot(index: Int): Rect {
    val layout = layout()
    val line =
      Rect(
        layout.getLineLeft(index),
        layout.getLineTop(index),
        layout.getLineRight(index),
        layout.getLineBottom(index),
      )
    return line.translate(textStart())
  }

  private fun cursorInRoot(): Rect = lineInRoot(layout().getLineForOffset(cursor()))

  /**
   * The text starts 16 dp inside the outline. A label that is a part of the field moves it down:
   * half of its 16 sp line above the outline and, for a high label, half of its height instead of
   * the 16 dp. A large font scales 16 sp less than twice 8 sp, so the line is halved in pixels.
   */
  private fun textStart(): Offset {
    val field = note().fetchSemanticsNode().positionInRoot
    val inField = hasText(label) and hasAnyAncestor(hasTestTag(PlaceEditorTags.INVENTORY_NOTE))
    val inner =
      compose.onAllNodes(inField, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
    val padding = px(16.dp)
    val top =
      if (inner == null) padding
      else with(compose.density) { 16.sp.toPx() / 2f } + max(padding, inner.size.height / 2f)
    return field + Offset(padding, top)
  }

  /** Brings [y] to the middle of the form, or as close to it as the form scrolls. */
  private fun scrollTo(y: Float) {
    val delta = y - viewport().center.y
    form().performSemanticsAction(SemanticsActions.ScrollBy) { scroll ->
      assertTrue(scroll(0f, delta), "setup: the form scrolls")
    }
    settle()
  }

  private fun showKeyboard(height: Dp) {
    keyboardPx = px(height).toInt()
    val insets =
      WindowInsetsCompat.Builder()
        .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, keyboardPx))
        .setVisible(WindowInsetsCompat.Type.ime(), keyboardPx > 0)
        .build()
    compose.runOnIdle {
      WindowCompat.setDecorFitsSystemWindows((hostView.context as Activity).window, false)
      // The sheet is a window of its own.
      WindowInspector.getGlobalWindowViews()
        .map { it.rootView }
        .forEach { ViewCompat.dispatchApplyWindowInsets(it, insets) }
    }
    settle()
    assertTrue(viewport().bottom <= keyboardTop() + 1f, "setup: the form is under the keyboard")
  }

  private fun keyboardTop(): Float =
    noteRoot().fetchSemanticsNode().size.height.toFloat() - keyboardPx

  private fun assertWhole(node: SemanticsNode, what: String) {
    val bounds = node.boundsInRoot
    assertTrue(bounds.height >= node.size.height - 1f, "$what is cut: $bounds of ${node.size}")
    assertTrue(bounds.bottom <= keyboardTop() + 1f, "$what is under the keyboard: $bounds")
  }

  private fun counter(): String =
    context.resources.getQuantityString(
      CoreUiR.plurals.place_editor_inventory_note_length,
      text.length,
      text.length,
      INVENTORY_NOTE_MAX_LENGTH,
    )

  /** Words of 11 letters with the space: no length used by the tests ends with a space. */
  private fun letters(length: Int): String {
    val russian = context.resources.configuration.locales[0].language == "ru"
    val word = if (russian) "сэндбэгами " else "kettlebell "
    return word.repeat(length / word.length + 1).take(length)
  }

  private fun settle(millis: Long = SETTLE_MS) {
    compose.waitForIdle()
    compose.mainClock.advanceTimeBy(millis)
    compose.mainClock.advanceTimeByFrame()
    compose.waitForIdle()
  }

  private fun px(size: Dp): Float = with(compose.density) { size.toPx() }

  /** The bounds of the node with the part that is scrolled away. */
  private fun SemanticsNode.whole(): Rect =
    Rect(positionInRoot, Offset(positionInRoot.x + size.width, positionInRoot.y + size.height))

  private companion object {
    val holdsNote = hasAnyDescendant(hasTestTag(PlaceEditorTags.INVENTORY_NOTE))

    val place =
      PlaceDraft(
        id = "gym",
        name = "Gym",
        type = PlaceType.Gym,
        weatherMatters = false,
        inventory = mapOf(EquipmentRef.BuiltIn(Equipment.Barbell) to EquipmentStatus.Available),
      )
  }
}
