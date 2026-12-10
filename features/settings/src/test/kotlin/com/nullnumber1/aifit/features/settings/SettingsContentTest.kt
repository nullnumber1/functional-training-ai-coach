package com.nullnumber1.aifit.features.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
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
  fun `equipment counts are separate badges and all zeros read Not set up`() {
    val state = mutableStateOf(previewSettingsUiState)
    compose.setContent {
      AppTheme { Surface { NoOpSettingsContent(state = state.value) } }
    }

    compose.onNodeWithText("11 available").assertExists()
    compose.onNodeWithText("2 missing").assertExists()
    compose.onNodeWithText("4 not checked").assertExists()
    compose.onNodeWithText("\u00B7", substring = true).assertDoesNotExist()

    state.value = previewSettingsUiState.copy(equipmentSummary = EquipmentSummary(12, 0, 3))
    compose.waitForIdle()

    compose.onNodeWithText("12 available").assertExists()
    compose.onNodeWithText("0 missing").assertDoesNotExist()
    compose.onNodeWithText("3 not checked").assertExists()

    state.value = previewSettingsUiState.copy(equipmentSummary = EquipmentSummary(0, 0, 0))
    compose.waitForIdle()

    compose.onNodeWithText("Not set up").assertExists()
    compose.onNodeWithText("available", substring = true).assertDoesNotExist()
    compose.onNodeWithText("not checked", substring = true).assertDoesNotExist()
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
