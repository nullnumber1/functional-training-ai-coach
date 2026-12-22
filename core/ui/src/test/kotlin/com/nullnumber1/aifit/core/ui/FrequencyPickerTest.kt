package com.nullnumber1.aifit.core.ui

import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.component.FrequencyPicker
import com.nullnumber1.aifit.core.ui.component.FrequencyPickerTags
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class FrequencyPickerTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `stored custom value opens other with the value`() {
    compose.setContent {
      AppTheme { FrequencyPicker(value = 6, onValueChange = {}, optionLabel = { "$it per week" }) }
    }

    compose.onNodeWithText("Other").assertIsSelected()
    compose.onNodeWithTag(FrequencyPickerTags.FIELD).assertTextContains("6")
  }

  @Test
  fun `empty custom field shows the range hint without the error and reports null`() {
    val values = mutableListOf<Int?>()
    compose.setContent {
      AppTheme {
        FrequencyPicker(value = null, onValueChange = { values += it }, optionLabel = { "$it" })
      }
    }

    compose.onNodeWithText("Other").performClick()

    compose.onNodeWithText("From 1 to 7").assertExists()
    compose.onNodeWithText("Enter a number from 1 to 7").assertDoesNotExist()
    compose
      .onNodeWithTag(FrequencyPickerTags.FIELD)
      .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Error))
    assertEquals(listOf<Int?>(null), values)
  }

  @Test
  fun `out of range entry after typing shows the error and the error state`() {
    compose.setContent {
      AppTheme { FrequencyPicker(value = null, onValueChange = {}, optionLabel = { "$it" }) }
    }

    compose.onNodeWithText("Other").performClick()
    assertRangeHintShown()
    compose.onNodeWithTag(FrequencyPickerTags.FIELD).performTextInput("9")

    compose.onNodeWithText("Enter a number from 1 to 7").assertExists()
    compose.onNodeWithText("From 1 to 7").assertDoesNotExist()
    compose
      .onNodeWithTag(FrequencyPickerTags.FIELD)
      .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Error))
  }

  @Test
  fun `leaving the empty field shows the error`() {
    compose.setContent {
      AppTheme { FrequencyPicker(value = null, onValueChange = {}, optionLabel = { "$it" }) }
    }

    compose.onNodeWithText("Other").performClick()
    compose.onNodeWithTag(FrequencyPickerTags.FIELD).performClick()
    assertRangeHintShown()

    compose.onNodeWithTag(FrequencyPickerTags.FIELD).performImeAction()

    compose.onNodeWithText("Enter a number from 1 to 7").assertExists()
    compose.onNodeWithText("From 1 to 7").assertDoesNotExist()
    compose
      .onNodeWithTag(FrequencyPickerTags.FIELD)
      .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Error))
  }

  @Test
  fun `clearing a typed value shows the error`() {
    compose.setContent {
      AppTheme { FrequencyPicker(value = null, onValueChange = {}, optionLabel = { "$it" }) }
    }

    compose.onNodeWithText("Other").performClick()
    assertRangeHintShown()
    compose.onNodeWithTag(FrequencyPickerTags.FIELD).performTextInput("5")
    compose.onNodeWithText("Enter a number from 1 to 7").assertDoesNotExist()

    compose.onNodeWithTag(FrequencyPickerTags.FIELD).performTextClearance()

    compose.onNodeWithText("Enter a number from 1 to 7").assertExists()
  }

  @Test
  fun `picking a quick option resets the error`() {
    compose.setContent {
      AppTheme { FrequencyPicker(value = null, onValueChange = {}, optionLabel = { "$it" }) }
    }

    compose.onNodeWithText("Other").performClick()
    assertRangeHintShown()
    compose.onNodeWithTag(FrequencyPickerTags.FIELD).performTextInput("9")
    compose.onNodeWithText("Enter a number from 1 to 7").assertExists()

    compose.onNodeWithText("2").performClick()
    compose.onNodeWithText("Other").performClick()

    assertRangeHintShown()
  }

  private fun assertRangeHintShown() {
    compose.onNodeWithText("From 1 to 7").assertExists()
    compose.onNodeWithText("Enter a number from 1 to 7").assertDoesNotExist()
  }

  @Test
  fun `out of range entry keeps the error and reports null`() {
    val values = mutableListOf<Int?>()
    compose.setContent {
      AppTheme {
        FrequencyPicker(value = null, onValueChange = { values += it }, optionLabel = { "$it" })
      }
    }

    compose.onNodeWithText("Other").performClick()
    compose.onNodeWithTag(FrequencyPickerTags.FIELD).performTextInput("9")

    compose.onNodeWithText("Enter a number from 1 to 7").assertExists()
    assertEquals(listOf<Int?>(null, null), values)
  }

  @Test
  fun `in range entry hides the error and reports the number`() {
    val values = mutableListOf<Int?>()
    compose.setContent {
      AppTheme {
        FrequencyPicker(value = null, onValueChange = { values += it }, optionLabel = { "$it" })
      }
    }

    compose.onNodeWithText("Other").performClick()
    compose.onNodeWithTag(FrequencyPickerTags.FIELD).performTextInput("5")

    compose.onNodeWithText("Enter a number from 1 to 7").assertDoesNotExist()
    assertEquals(listOf<Int?>(null, 5), values)
  }

  @Test fun otherLight() = capture(ThemeMode.Light, "frequency_picker_other_light")

  @Test fun otherDark() = capture(ThemeMode.Dark, "frequency_picker_other_dark")

  private fun capture(mode: ThemeMode, name: String) {
    val theme = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent {
      AppTheme(theme.value) {
        Surface {
          FrequencyPicker(value = 5, onValueChange = {}, optionLabel = { "$it per week" })
        }
      }
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }
}
