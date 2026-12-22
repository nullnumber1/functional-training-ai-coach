package com.nullnumber1.aifit.features.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.component.FrequencyPickerTags
import com.nullnumber1.aifit.core.ui.testing.ExcludeFromScreenLayoutGuard
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
class SettingsContentTest {
  private val dispatcher = StandardTestDispatcher()

  @get:Rule val compose = createComposeRule(ComposeUiTestConfig(effectContext = dispatcher))

  @Test
  fun `settings content screenshots are covered by the layout guard`() {
    assertNull(
      SettingsContentScreenshotTest::class
        .java
        .getAnnotation(
          ExcludeFromScreenLayoutGuard::class.java,
        ),
    )
  }

  @Test
  fun `snackbar is shown before the host clears the message`() {
    val events = mutableListOf<String>()
    val message = mutableStateOf<SettingsMessage?>(SettingsMessage.Exported)
    compose.setContent {
      AppTheme {
        Surface {
          NoOpSettingsContent(
            state = previewSettingsUiState.copy(message = message.value),
            modifier = Modifier.fillMaxSize(),
            onMessageShown = {
              events += "acknowledged"
              message.value = null
            },
          )
        }
      }
    }

    compose.onNodeWithText("Exported").assertIsDisplayed()
    assertEquals(emptyList<String>(), events)

    dispatcher.scheduler.advanceTimeBy(10_000)
    dispatcher.scheduler.runCurrent()
    compose.waitForIdle()

    assertEquals(listOf("acknowledged"), events)
    assertNull(message.value)
    compose.onNodeWithText("Exported").assertIsNotDisplayed()
  }

  @Test
  fun `save failure is shown in the snackbar`() {
    compose.setContent {
      AppTheme {
        Surface {
          NoOpSettingsContent(
            state = previewSettingsUiState.copy(message = SettingsMessage.SaveFailed),
            modifier = Modifier.fillMaxSize(),
          )
        }
      }
    }

    compose.onNodeWithText("Could not save the setting. Please try again.").assertIsDisplayed()
  }

  @Test
  fun `places show their type and available count and carried items have no status`() {
    val state = mutableStateOf(previewSettingsUiState)
    compose.setContent {
      AppTheme { Surface { NoOpSettingsContent(state = state.value) } }
    }

    compose.onNodeWithText("Places").assertIsDisplayed()
    compose.onNodeWithText("Gym").assertIsDisplayed()
    compose.onNodeWithText("11 available").assertExists()
    compose.onNodeWithText("2 items").assertExists()
    compose.onNodeWithText("\u00B7", substring = true).assertDoesNotExist()

    state.value =
      previewSettingsUiState.copy(
        places = listOf(Place("home", "Home", PlaceType.Home)),
        carriedCount = 0,
      )
    compose.waitForIdle()

    compose.onNodeWithText("Home").assertIsDisplayed()
    compose.onNodeWithText("0 available").assertExists()
    compose.onNodeWithText("None selected").assertExists()
    compose.onNodeWithText("Gym").assertDoesNotExist()
  }

  @Test
  fun `stored custom frequency opens other and a new value is reported`() {
    val saved = mutableListOf<Int>()
    compose.setContent {
      AppTheme {
        Surface {
          NoOpSettingsContent(
            state = previewSettingsUiState.copy(frequency = 6),
            onFrequency = { saved += it },
          )
        }
      }
    }

    compose.onNodeWithText("Other").performScrollTo().assertIsSelected()
    compose.onNodeWithTag(FrequencyPickerTags.FIELD).performScrollTo().assertTextContains("6")
    compose.onNodeWithTag(FrequencyPickerTags.FIELD).performTextReplacement("4")

    assertEquals(listOf(4), saved)
  }

  @Test
  fun `picking other with an empty field keeps the stored frequency`() {
    val saved = mutableListOf<Int>()
    val state = mutableStateOf(previewSettingsUiState.copy(frequency = 2))
    compose.setContent {
      AppTheme {
        Surface {
          NoOpSettingsContent(
            state = state.value,
            onFrequency = {
              saved += it
              state.value = state.value.copy(frequency = it)
            },
          )
        }
      }
    }

    compose.onNodeWithText("Other").performScrollTo().performClick()
    compose.onNodeWithTag(FrequencyPickerTags.FIELD).performScrollTo()

    compose.onNodeWithText("From 1 to 7").assertExists()
    compose.onNodeWithText("Enter a number from 1 to 7").assertDoesNotExist()
    assertEquals(emptyList<Int>(), saved)
    assertEquals(2, state.value.frequency)
  }

  @Test
  fun `palette row opens the chooser only without dynamic color`() {
    var opens = 0
    val dynamic = mutableStateOf(false)
    compose.setContent {
      AppTheme {
        Surface {
          NoOpSettingsContent(
            state =
              previewSettingsUiState.copy(
                dynamicColor = dynamic.value,
                palette = PaletteUi.Ocean,
              ),
            modifier = Modifier.fillMaxSize(),
            onPalette = { opens++ },
          )
        }
      }
    }

    compose.onNodeWithText("Color palette").performClick()
    assertEquals(1, opens)

    dynamic.value = true
    compose.waitForIdle()
    compose.onNodeWithText("Wallpaper colors are in use").assertIsDisplayed()
    compose.onNodeWithText("Color palette").performClick()
    assertEquals(1, opens)
  }
}
