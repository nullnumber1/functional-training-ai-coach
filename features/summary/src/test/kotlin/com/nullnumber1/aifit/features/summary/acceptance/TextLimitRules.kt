package com.nullnumber1.aifit.features.summary.acceptance

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test

private const val LIMIT = 2_000

/** One character for the user, 4, 4 and 8 units of the limit. */
private const val FLAG = "\uD83C\uDDEB\uD83C\uDDEE"
private const val SKIN_TONE = "\uD83D\uDC4D\uD83C\uDFFD"
private const val FAMILY = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67"

/**
 * Rules of #702 for one field with a limit of 2,000. The field is used on its connected screen, and
 * every check compares the shown text, the cursor and the text kept by the view model.
 */
abstract class TextLimitRules {
  @get:Rule val compose = createComposeRule()

  private var visible by mutableStateOf(true)

  /** The text that the view model keeps now. */
  protected abstract val kept: String

  /** Prepares a screen whose field has [text]. */
  protected abstract fun prepare(text: String)

  @Composable protected abstract fun Screen()

  /** The field, scrolled into view. */
  protected abstract fun field(): SemanticsNodeInteraction

  @Test
  fun `a letter in the middle of a full text is rejected`() {
    open(FULL)
    select(TextRange(5))

    type("M")

    assertField(FULL, cursor = 5)
  }

  @Test
  fun `a text pasted in the middle is cut to the room and the end stays`() {
    open("first" + "x".repeat(1_987) + "ENDed")
    select(TextRange(5))

    type("12345")

    assertField("first123" + "x".repeat(1_987) + "ENDed", cursor = 8)
  }

  @Test
  fun `a longer text over a selection gets the room of the selection`() {
    open(FULL)
    select(TextRange(0, 5))

    type("1234567")

    assertField("12345" + "x".repeat(1_990) + "ENDed", cursor = 5)
  }

  @Test
  fun `a composed emoji is accepted whole or not at all`() {
    listOf(FLAG to 4, SKIN_TONE to 4, FAMILY to 8).forEachIndexed { index, (emoji, size) ->
      val short = "x".repeat(LIMIT - size + 1)
      if (index == 0) {
        // A field that was never touched may have its cursor at the start.
        open(short)
        select(TextRange(short.length))
      } else {
        replace(short)
      }
      type(emoji)
      assertField(short)

      val fits = "x".repeat(LIMIT - size)
      replace(fits)
      type(emoji)
      assertField(fits + emoji)
    }
  }

  @Test
  fun `deleted characters free exactly their room`() {
    open(FULL)
    select(TextRange(5, 7))
    type("")
    assertField("first" + "x".repeat(1_988) + "ENDed", cursor = 5)

    listOf("1", "2", "3").forEach(::type)

    assertField("first12" + "x".repeat(1_988) + "ENDed", cursor = 7)
  }

  @Test
  fun `the same text pasted twice in one frame is cut once`() {
    open("first" + "x".repeat(1_982) + "ENDed")
    select(TextRange(5))
    val insert = checkNotNull(field().fetchSemanticsNode().config[INSERT].action)

    compose.runOnUiThread {
      val accepted = List(2) { insert(AnnotatedString("12345")) }
      check(accepted.first()) { "setup: the field takes no text" }
    }
    compose.waitForIdle()

    assertField("first12345123" + "x".repeat(1_982) + "ENDed", cursor = 13)
  }

  @Test
  fun `a field opened again keeps the full text and its limit`() {
    open(FULL)
    compose.runOnIdle { visible = false }
    compose.waitForIdle()
    compose.runOnIdle { visible = true }
    compose.waitForIdle()

    select(TextRange(5))
    type("M")

    assertField(FULL, cursor = 5)
  }

  @Test
  fun `below the limit typing and pasting and replacing work as before`() {
    open("less lume")
    select(TextRange(5))
    type("v")
    type("o")
    assertField("less volume", cursor = 7)

    select(TextRange(0, 4))
    type("much more")
    assertField("much more volume", cursor = 9)

    select(TextRange(16))
    type(FAMILY)
    assertField("much more volume$FAMILY")
  }

  protected fun open(text: String) {
    prepare(text)
    show()
    assertEquals(brief(text), brief(shown()), "setup: the text of the field")
  }

  protected fun show() {
    compose.setContent { AppTheme { Surface { Box { if (visible) Screen() } } } }
    compose.waitForIdle()
  }

  protected fun select(range: TextRange) {
    field().performTextInputSelection(range)
    compose.waitForIdle()
  }

  /** One change of the keyboard: a letter, or a paste as one piece. */
  protected fun type(text: String) {
    field().performTextInput(text)
    compose.waitForIdle()
  }

  protected fun assertField(text: String, cursor: Int = text.length) {
    assertEquals(brief(text), brief(shown()), "the shown text")
    assertEquals(brief(text), brief(kept), "the text of the view model")
    val selection = field().fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]
    assertEquals(TextRange(cursor), selection, "the cursor")
  }

  private fun replace(text: String) {
    select(TextRange(0, shown().length))
    type("")
    type(text)
    assertEquals(brief(text), brief(shown()), "setup: the text of the field")
  }

  private fun shown(): String =
    field().fetchSemanticsNode().config[SemanticsProperties.EditableText].text

  /** Names long runs by their length, so a failure can be read. */
  private fun brief(text: String): String =
    text.replace(Regex("x{20,}")) { "<${it.value.length} x>" }

  protected companion object {
    /** 2,000 characters; the end differs from the filling. */
    val FULL = "first" + "x".repeat(1_990) + "ENDed"

    val INSERT = SemanticsActions.InsertTextAtCursor
  }
}

/** The rules for a field whose text is in the saved state of the screen. */
abstract class RestoredTextLimitRules : TextLimitRules() {
  /** Prepares a new process that finds [text] in the saved state. */
  protected abstract fun restore(text: String)

  /** Prepares a new process with the saved state of the current one. */
  protected abstract fun restart()

  @Test
  fun `a full text is restored whole and a letter in its middle is rejected`() {
    prepare(FULL)
    restart()
    show()
    assertEquals(FULL.length, kept.length, "setup: the restored text")

    select(TextRange(5))
    type("M")

    assertField(FULL, cursor = 5)
  }

  @Test
  fun `a stored text over the limit is cut once and typing deletes nothing more`() {
    restore("first" + "x".repeat(1_990) + "ENDed and more")
    show()

    select(TextRange(5))
    type("M")

    assertField(FULL, cursor = 5)
  }

  @Test
  fun `a stored text over the limit ends with a whole character`() {
    restore("first" + "x".repeat(1_990) + FAMILY)
    show()

    select(TextRange(5))
    assertField("first" + "x".repeat(1_990), cursor = 5)
  }
}
