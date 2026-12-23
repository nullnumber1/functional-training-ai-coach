package com.nullnumber1.aifit.features.checkin

import android.app.Activity
import android.view.View
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Check-in in a window lower than 480 dp (#693): the action ends the form, and the note that is
 * being edited is shown whole above the keyboard. The keyboard is an inset in pixels at xxhdpi.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w891dp-h411dp-land-xxhdpi")
class CheckinLowWindowTest {
  @get:Rule val compose = createComposeRule()

  private val theme = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))
  private var state by mutableStateOf(CheckinUiState())
  private var generated = 0
  private var hostView: View? = null

  @Test fun noteAboveKeyboardLandscapeEnFont1() = checkNote(LANDSCAPE_KEYBOARD_PX)

  @Test
  @Config(qualifiers = "en-w891dp-h411dp-land-xxhdpi", fontScale = 2f)
  fun noteAboveKeyboardLandscapeEnFont2() = checkNote(LANDSCAPE_KEYBOARD_PX)

  @Test
  @Config(qualifiers = "ru-w891dp-h411dp-land-xxhdpi")
  fun noteAboveKeyboardLandscapeRuFont1() = checkNote(LANDSCAPE_KEYBOARD_PX)

  @Test
  @Config(qualifiers = "ru-w891dp-h411dp-land-xxhdpi", fontScale = 2f)
  fun noteAboveKeyboardLandscapeRuFont2() = checkNote(LANDSCAPE_KEYBOARD_PX)

  @Test
  @Config(qualifiers = "en-w411dp-h450dp-xxhdpi")
  fun noteAboveKeyboardSplitScreenEnFont1() = checkNote(LANDSCAPE_KEYBOARD_PX)

  @Test
  @Config(qualifiers = "ru-w411dp-h450dp-xxhdpi", fontScale = 2f)
  fun noteAboveKeyboardSplitScreenRuFont2() = checkNote(LANDSCAPE_KEYBOARD_PX)

  @Test
  @Config(qualifiers = "ru-w411dp-h700dp-xxhdpi", fontScale = 2f)
  fun noteAboveKeyboardThatMakesTheWindowLow() = checkNote(PORTRAIT_KEYBOARD_PX)

  /** The action moves between the bar and the form; the field must not notice. */
  @Test
  @Config(qualifiers = "en-w411dp-h700dp-xxhdpi")
  fun keyboardKeepsFocusTextAndCursor() {
    render()
    val note = compose.onNode(hasSetTextAction())
    note.performScrollTo().performClick()
    note.performTextInput("left knee")
    note.performTextInputSelection(TextRange(CURSOR))

    listOf(PORTRAIT_KEYBOARD_PX, 0, PORTRAIT_KEYBOARD_PX).forEach { keyboard ->
      showKeyboard(keyboard)
      note.assertIsFocused()
      val config = note.fetchSemanticsNode().config
      assertEquals("left knee", config[SemanticsProperties.EditableText].text)
      assertEquals(TextRange(CURSOR), config[SemanticsProperties.TextSelectionRange])
    }
    note.performTextInput("!")
    assertEquals("left! knee", state.note)
  }

  @Test
  fun actionEndsTheFormAndActsOnce() {
    // The action is disabled until a duration is chosen.
    state = CheckinUiState(minutes = CheckinUiState.SHORT_MINUTES)
    render()
    val action = compose.onNodeWithTag(CheckinTags.PINNED)
    assertTrue(
      "the action covers the form",
      action.fetchSemanticsNode().positionInRoot.y >= compose.onRoot().bounds().bottom,
    )
    action.performScrollTo()
    compose.waitForIdle()
    val shown = action.bounds()
    assertTrue("the action is not shown whole: $shown", shown.bottom <= height())
    action.performClick()
    assertEquals(1, generated)
  }

  @Test
  @Config(qualifiers = "en-w411dp-h480dp-xxhdpi")
  fun windowAtTheBreakpointKeepsTheActionPinned() {
    render()
    assertTrue(
      "the action is not pinned",
      compose.onNodeWithTag(CheckinTags.PINNED).bounds().bottom <= height(),
    )
  }

  @Test fun lowWindowEnFont1() = capture("checkin_low_window_en_font_1")

  @Test
  @Config(qualifiers = "en-w891dp-h411dp-land-xxhdpi", fontScale = 2f)
  fun lowWindowEnFont2() = capture("checkin_low_window_en_font_2")

  @Test
  @Config(qualifiers = "ru-w891dp-h411dp-land-xxhdpi")
  fun lowWindowRuFont1() = capture("checkin_low_window_ru_font_1")

  @Test
  @Config(qualifiers = "ru-w891dp-h411dp-land-xxhdpi", fontScale = 2f)
  fun lowWindowRuFont2() = capture("checkin_low_window_ru_font_2")

  private fun checkNote(keyboard: Int) {
    render()
    val note = compose.onNode(hasSetTextAction())
    note.performScrollTo().performClick()
    showKeyboard(keyboard)

    val field = note.fetchSemanticsNode()
    val visible = field.boundsInRoot
    assertEquals("the field is cut: $visible", field.size.height.toFloat(), visible.height, 1f)
    val keyboardTop = height() - keyboard
    assertTrue("$visible is under the keyboard at $keyboardTop", visible.bottom <= keyboardTop)
    val action = compose.onNodeWithTag(CheckinTags.PINNED).bounds()
    assertTrue("$action covers the field $visible", !action.overlaps(visible))
  }

  private fun capture(name: String) {
    render()
    compose.onNodeWithTag(CheckinTags.PINNED).performScrollTo()
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }

  private fun render() {
    compose.setContent {
      hostView = LocalView.current
      AppTheme(theme.value) {
        Surface {
          CheckinScreen(
            state = state,
            onMinutes = {},
            onEnergy = {},
            onToggleArea = {},
            onNote = { state = state.copy(note = it) },
            onGenerate = { generated++ },
          )
        }
      }
    }
    compose.waitForIdle()
  }

  private fun showKeyboard(heightPx: Int) {
    compose.runOnIdle {
      val view = checkNotNull(hostView)
      WindowCompat.setDecorFitsSystemWindows((view.context as Activity).window, false)
      ViewCompat.dispatchApplyWindowInsets(
        view.rootView,
        WindowInsetsCompat.Builder()
          .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, heightPx))
          .setVisible(WindowInsetsCompat.Type.ime(), heightPx > 0)
          .build(),
      )
    }
    compose.waitForIdle()
  }

  private fun height(): Float = compose.onRoot().fetchSemanticsNode().size.height.toFloat()

  private fun SemanticsNodeInteraction.bounds(): Rect = fetchSemanticsNode().boundsInRoot

  private companion object {
    /** 200 dp. */
    const val LANDSCAPE_KEYBOARD_PX = 600
    /** 300 dp: a window of 700 dp keeps 400 dp. */
    const val PORTRAIT_KEYBOARD_PX = 900
    const val CURSOR = 4
  }
}
