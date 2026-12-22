package com.nullnumber1.aifit.features.onboarding.acceptance

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Acceptance tests of #701, part 2, in the place step of the onboarding on a phone held upright:
 * the counter of the note is above the keyboard while a long note is typed. One subclass is one
 * language and font.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
abstract class PlaceNoteFieldTypingCases {
  @get:Rule val compose = createComposeRule()

  private val stage by lazy { PlaceNoteFieldStage(compose) }

  // Acceptance criterion 1.
  @Test
  fun `the counter is above the keyboard from its first letter to the limit`() {
    stage.openAtEnd(BEFORE_COUNTER, KEYBOARD)

    for (length in BEFORE_COUNTER + 1..LIMIT) {
      stage.typeLetter()
      assertEquals(length, stage.text.length, "setup: the typed letters")
      stage.assertCursorLineVisible()
      if (length >= COUNTER_FROM) stage.assertCounterVisible() else stage.assertNoCounter()
    }
    stage.typeLetter()

    assertEquals(LIMIT, stage.text.length)
    stage.assertCounterVisible()
  }

  // Acceptance criterion 3.
  @Test
  fun `a short note keeps its cursor and Next above the keyboard`() {
    stage.openAtEnd(SHORT, KEYBOARD)

    repeat(10) {
      stage.typeLetter()
      stage.assertCursorLineVisible()
      stage.assertNoCounter()
    }

    stage.assertActionAboveKeyboard()
  }

  // Break scenario 1.
  @Test
  fun `the counter is above the keyboard after it was hidden and the field tapped again`() {
    stage.openAtEnd(NEAR_LIMIT, KEYBOARD)
    stage.hideKeyboard()

    stage.tap(PlaceNoteLine.Last, KEYBOARD)

    stage.assertCursorLineVisible()
    stage.assertCounterVisible()
  }

  // Break scenario 2.
  @Test
  fun `a restored note near the limit shows the counter after the first letter`() {
    stage.openAtEnd(NEAR_LIMIT, KEYBOARD)

    stage.typeLetter()

    stage.assertCursorLineVisible()
    stage.assertCounterVisible()
  }

  // Break scenario 5.
  @Test
  fun `the form stays at the cursor when the counter disappears`() {
    stage.openAtEnd(COUNTER_FROM + 2, KEYBOARD)
    assertTrue(stage.scrolled > 0f, "setup: the form is scrolled")

    repeat(5) {
      stage.deleteLetter()
      stage.assertCursorLineVisible()
      assertTrue(stage.scrolled > 0f, "${stage.text.length} letters: the form is at its start")
    }

    stage.assertNoCounter()
  }

  private companion object {
    val KEYBOARD = 320.dp
    const val LIMIT = 300
    const val COUNTER_FROM = 250
    const val BEFORE_COUNTER = 240
    const val NEAR_LIMIT = 260

    /** More than two lines at the normal font size. */
    const val SHORT = 160
  }
}

@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class PlaceNoteFieldTypingAcceptanceTest : PlaceNoteFieldTypingCases()

@Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
class PlaceNoteFieldTypingLargeAcceptanceTest : PlaceNoteFieldTypingCases()

@Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
class PlaceNoteFieldTypingRussianAcceptanceTest : PlaceNoteFieldTypingCases()

@Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
class PlaceNoteFieldTypingRussianLargeAcceptanceTest : PlaceNoteFieldTypingCases()

/** The same field in a low window, where one or two lines of it fit above the keyboard. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
abstract class PlaceNoteFieldLowWindowCases {
  @get:Rule val compose = createComposeRule()

  private val stage by lazy { PlaceNoteFieldStage(compose) }

  // Acceptance criterion 4.
  @Test
  fun `the first line is above the keyboard after a tap on it`() = assertTapped(PlaceNoteLine.First)

  @Test
  fun `a middle line is above the keyboard after a tap on it`() = assertTapped(PlaceNoteLine.Middle)

  @Test
  fun `the last line is above the keyboard after a tap on it`() = assertTapped(PlaceNoteLine.Last)

  // Acceptance criterion 2.
  @Test
  fun `the cursor line stays visible when the counter does not fit`() {
    stage.open(FILLED_NOTE.padEnd(BEFORE_COUNTER, 'o'))
    stage.tap(PlaceNoteLine.Last, HIGH_KEYBOARD)

    while (stage.text.length < LIMIT) {
      stage.typeLetter()
      stage.assertCursorLineVisible()
    }
  }

  private fun assertTapped(line: PlaceNoteLine) {
    stage.open(FILLED_NOTE)

    stage.tap(line, KEYBOARD)

    stage.assertCursorLineVisible()
  }

  private companion object {
    val KEYBOARD = 200.dp

    /** With suggestions over the keys: about one line of the field is left. */
    val HIGH_KEYBOARD = 240.dp
    const val LIMIT = 300
    const val BEFORE_COUNTER = 245

    /** Lines of its own, so their number does not depend on the width and the font. */
    val FILLED_NOTE =
      listOf("Kettlebell 24", "Barbell 20", "Rings", "Low ceiling", "Light sandbags")
        .joinToString("\n")
  }
}

@Config(qualifiers = "en-w891dp-h411dp-land-xxhdpi")
class PlaceNoteFieldLowWindowAcceptanceTest : PlaceNoteFieldLowWindowCases()

@Config(qualifiers = "en-w891dp-h411dp-land-xxhdpi", fontScale = 2f)
class PlaceNoteFieldLowWindowLargeAcceptanceTest : PlaceNoteFieldLowWindowCases()

@Config(qualifiers = "ru-w891dp-h411dp-land-xxhdpi")
class PlaceNoteFieldLowWindowRussianAcceptanceTest : PlaceNoteFieldLowWindowCases()

@Config(qualifiers = "ru-w891dp-h411dp-land-xxhdpi", fontScale = 2f)
class PlaceNoteFieldLowWindowRussianLargeAcceptanceTest : PlaceNoteFieldLowWindowCases()
