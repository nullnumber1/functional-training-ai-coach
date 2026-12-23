package com.nullnumber1.aifit.features.checkin.acceptance

import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.checkin.CheckinScreen
import com.nullnumber1.aifit.features.checkin.CheckinUiState
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val LAND = "w891dp-h411dp-land-xxhdpi"
private const val SPLIT = "w411dp-h450dp-xxhdpi"

/** Keyboards that leave about 200 dp of a low window. */
private const val LAND_KEYBOARD = 200
private const val SPLIT_KEYBOARD = 250

/** A keyboard that makes a window of 700 dp low. */
private const val TALL_KEYBOARD = 300
private const val FORM_NOTE = "Rack is busy"

/** Acceptance tests of #693: the check-in form in a window lower than 480 dp. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-$LAND")
class LowWindowCheckinAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val form = LowWindowForm(compose)
  private var state by
    mutableStateOf(
      CheckinUiState(
        minutes = CheckinUiState.SHORT_MINUTES,
        note = FORM_NOTE,
        places = listOf(Place("home", "Home", PlaceType.Home)),
        selectedPlaceId = "home",
      ),
    )

  @Test fun `Generate scrolls with the form in landscape`() = assertGenerateInForm()

  @Test
  @Config(qualifiers = "ru-$LAND", fontScale = 2f)
  fun `Generate scrolls with the Russian form in landscape at double font`() =
    assertGenerateInForm()

  @Test
  @Config(qualifiers = "ru-$SPLIT")
  fun `Generate scrolls with the Russian form in a short window`() = assertGenerateInForm()

  @Test
  @Config(qualifiers = "en-$SPLIT", fontScale = 2f)
  fun `Generate scrolls with the form in a short window at double font`() = assertGenerateInForm()

  @Test
  fun `the focused note is fully visible above the keyboard in landscape`() =
    assertNoteVisible(LAND_KEYBOARD)

  @Test
  @Config(qualifiers = "ru-$LAND")
  fun `the focused note is fully visible above the keyboard in Russian landscape`() =
    assertNoteVisible(LAND_KEYBOARD)

  @Test
  @Config(qualifiers = "en-$SPLIT")
  fun `the focused note is fully visible above the keyboard in a short window`() =
    assertNoteVisible(SPLIT_KEYBOARD)

  @Test
  @Config(qualifiers = "ru-$SPLIT")
  fun `the focused note is fully visible above the keyboard in a short Russian window`() =
    assertNoteVisible(SPLIT_KEYBOARD)

  @Test
  @Config(fontScale = 2f)
  fun `the line of the cursor is visible in landscape at double font`() =
    assertCursorVisible(LAND_KEYBOARD)

  @Test
  @Config(qualifiers = "ru-$LAND", fontScale = 2f)
  fun `the line of the cursor is visible in Russian landscape at double font`() =
    assertCursorVisible(LAND_KEYBOARD)

  @Test
  @Config(qualifiers = "en-$SPLIT", fontScale = 2f)
  fun `the line of the cursor is visible in a short window at double font`() =
    assertCursorVisible(SPLIT_KEYBOARD)

  @Test
  @Config(qualifiers = "ru-$SPLIT", fontScale = 2f)
  fun `the line of the cursor is visible in a short Russian window at double font`() =
    assertCursorVisible(SPLIT_KEYBOARD)

  @Test
  @Config(qualifiers = "en-w411dp-h700dp-xxhdpi")
  fun `Generate scrolls when only the keyboard makes the window low`() {
    open()
    form.assertGeneratePinned()

    form.tapNote(TALL_KEYBOARD)

    form.assertNoteFullyVisible()
    form.assertGenerateScrolls()
  }

  @Test
  @Config(qualifiers = "en-w411dp-h700dp-xxhdpi")
  fun `the keyboard keeps the focus and the text and the cursor when it opens and closes`() {
    open()
    form.tapNote(0)
    form.note.performTextInputSelection(TextRange(4))

    form.showKeyboard(TALL_KEYBOARD)
    assertEditing()
    form.assertGenerateScrolls()
    assertEditing()

    form.hideKeyboard()
    assertEditing()
    form.assertGeneratePinned()
  }

  @Test
  @Config(qualifiers = "en-w411dp-h480dp-xxhdpi")
  fun `Generate stays pinned in a window of 480 dp`() {
    open()

    form.assertGeneratePinned()
  }

  @Test
  @Config(qualifiers = "en-w891dp-h480dp-land-xxhdpi")
  fun `Generate stays pinned in a wide window of 480 dp`() {
    open()

    form.assertGeneratePinned()
  }

  private fun assertGenerateInForm() {
    open()

    form.assertGenerateScrolls()
    compose.assertScreenLayout()
  }

  private fun assertNoteVisible(keyboardDp: Int) {
    open()

    form.tapNote(keyboardDp)

    form.assertNoteFullyVisible()
    form.assertGenerateScrolls()
  }

  private fun assertCursorVisible(keyboardDp: Int) {
    open()

    form.tapNote(keyboardDp)

    form.assertCursorLineVisible()
    form.assertGenerateScrolls()
  }

  private fun assertEditing() {
    form.note.assertIsFocused()
    assertEquals(FORM_NOTE, form.noteText)
    assertEquals(TextRange(4), form.cursor)
  }

  private fun open() {
    form.setContent {
      AppTheme {
        Surface {
          CheckinScreen(
            state = state,
            onMinutes = {},
            onEnergy = {},
            onToggleArea = {},
            onNote = { state = state.copy(note = it) },
            onGenerate = {},
          )
        }
      }
    }
    compose.waitForIdle()
  }
}
