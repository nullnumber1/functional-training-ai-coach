package com.nullnumber1.aifit.features.settings.acceptance

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextRange
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.place.PlaceEditorTags
import com.nullnumber1.aifit.features.settings.SettingsTags
import com.nullnumber1.aifit.features.settings.vm.SettingsEvent
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** One character for the user, 2, 4, 4 and 8 units of the limit. */
private const val FACE = "\uD83D\uDE00"
private const val FLAG = "\uD83C\uDDE6\uD83C\uDDF2"
private const val SKIN_TONE = "\uD83D\uDC4D\uD83C\uDFFD"
private const val FAMILY = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67"

/** Acceptance tests of #702: "Place and equipment notes", 300 characters. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
class TextLimitPlaceNoteAcceptanceTest : StoredTextLimitRules(limit = 300) {
  override val kept: String
    get() = checkNotNull(state.placeDraft).inventoryNote

  override fun storeText(text: String) = store(note = text)

  override fun openField() = send(SettingsEvent.OpenPlace("gym"))

  override fun field(): SemanticsNodeInteraction =
    compose.onNodeWithTag(PlaceEditorTags.INVENTORY_NOTE)

  @Test
  fun `three letters after the first word of a full note change nothing`() {
    val note = "Rack " + "x".repeat(290) + "ENDed"
    open(note)
    select(TextRange(4))

    type("MID")

    assertField(note, cursor = 4)
    compose.onNodeWithText("300 characters of 300").assertExists()
  }

  @Test
  fun `letters at the start of a full note are rejected`() {
    open(full)
    select(TextRange(0))

    type("MID")

    assertField(full, cursor = 0)
  }

  @Test
  fun `letters at the end of a full note are rejected`() {
    open(full)
    select(TextRange(300))

    type("MID")

    assertField(full, cursor = 300)
  }

  @Test
  fun `a text pasted at the start is cut to the room`() {
    open("first" + "x".repeat(287) + "ENDed")
    select(TextRange(0))

    type("12345")

    assertField("123first" + "x".repeat(287) + "ENDed", cursor = 3)
  }

  @Test
  fun `a text pasted at the end is cut to the room`() {
    open("first" + "x".repeat(287) + "ENDed")
    select(TextRange(297))

    type("12345")

    assertField("first" + "x".repeat(287) + "ENDed123", cursor = 300)
  }

  @Test
  fun `a pasted text stops at the first character that does not fit`() {
    open("first" + "x".repeat(286) + "ENDed")
    select(TextRange(5))

    type("12" + FLAG + "3")

    assertField("first12" + "x".repeat(286) + "ENDed", cursor = 7)
  }

  @Test
  fun `a longer text over a selection made backwards gets its room`() {
    open(full)
    select(TextRange(5, 0))

    type("1234567")

    assertField("12345" + "x".repeat(290) + "ENDed", cursor = 5)
  }

  @Test
  fun `a longer text over the selected end gets its room`() {
    open(full)
    select(TextRange(295, 300))

    type("1234567")

    assertField("first" + "x".repeat(290) + "12345", cursor = 300)
  }

  @Test
  fun `a simple emoji at the end is accepted whole or not at all`() {
    open("x".repeat(299))
    type(FACE)
    assertField("x".repeat(299))

    replace("x".repeat(298))
    type(FACE)
    assertField("x".repeat(298) + FACE)
  }

  @Test
  fun `a simple emoji in the middle is accepted whole or not at all`() {
    checkEmojiInTheMiddle(FACE, size = 2)
  }

  @Test
  fun `a flag in the middle is accepted whole or not at all`() {
    checkEmojiInTheMiddle(FLAG, size = 4)
  }

  @Test
  fun `an emoji with a skin tone in the middle is accepted whole or not at all`() {
    checkEmojiInTheMiddle(SKIN_TONE, size = 4)
  }

  @Test
  fun `a family emoji in the middle is accepted whole or not at all`() {
    checkEmojiInTheMiddle(FAMILY, size = 8)
  }

  @Test
  fun `another field and back keeps the full note and its limit`() {
    open(full)

    compose.onNodeWithTag(PlaceEditorTags.NAME).performScrollTo().performClick()
    settle()
    assertEquals(full, storedNote)
    select(TextRange(5))
    type("M")

    assertField(full, cursor = 5)
  }

  @Test
  fun `a note filled and saved opens again in full and keeps its limit`() {
    open("first" + "x".repeat(286) + "ENDed")
    select(TextRange(5))
    type("1234")

    compose.onNodeWithTag(PlaceEditorTags.SAVE).performScrollTo().performClick()
    settle()
    field().assertDoesNotExist()
    compose.onNodeWithTag(SettingsTags.placeRow("gym")).performClick()
    settle()
    assertTexts("first1234" + "x".repeat(286) + "ENDed")
    select(TextRange(5))
    type("M")

    assertField("first1234" + "x".repeat(286) + "ENDed", cursor = 5)
    assertEquals("first1234" + "x".repeat(286) + "ENDed", storedNote)
  }

  private fun checkEmojiInTheMiddle(emoji: String, size: Int) {
    val filling = 300 - 10 - size
    open("first" + "x".repeat(filling + 1) + "ENDed")
    select(TextRange(5))
    type(emoji)
    assertField("first" + "x".repeat(filling + 1) + "ENDed", cursor = 5)

    select(TextRange(5, 6))
    type("")
    type(emoji)

    assertField("first" + emoji + "x".repeat(filling) + "ENDed", cursor = 5 + size)
  }
}
