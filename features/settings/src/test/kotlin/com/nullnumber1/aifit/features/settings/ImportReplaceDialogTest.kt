package com.nullnumber1.aifit.features.settings

import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ImportReplaceDialogTest {
  @get:Rule val compose = createComposeRule()

  private val host = Host()
  private val events = mutableListOf<String>()

  @Test
  fun `selection opens the dialog, cancel closes it without importing, replace imports once`() {
    setContent()

    compose.onNodeWithText("Import from file").performScrollTo().performClick()
    assertEquals(0, host.confirmations)
    assertEquals(0, host.dismissals)
    compose.onNodeWithText("Replace all data?").assertExists()
    compose
      .onNodeWithText(
        "All workouts, exercises and the coach journal will be replaced. " +
          "Your current data will not be saved. Export it first if you want to keep it.",
      )
      .assertExists()

    compose.onNodeWithText("Cancel").performClick()
    compose.onNodeWithText("Replace all data?").assertDoesNotExist()
    assertEquals(listOf("dismiss"), events)
    assertEquals(0, host.confirmations)

    compose.onNodeWithText("Import from file").performScrollTo().performClick()
    compose.onNodeWithText("Replace all data?").assertExists()
    compose.onNodeWithText("Replace").performClick()
    compose.onNodeWithText("Replace all data?").assertDoesNotExist()
    assertEquals(listOf("dismiss", "confirm"), events)
    assertEquals(1, host.confirmations)
  }

  /** The host plays the role of the ViewModel: it owns the selected Uri across recompositions. */
  private fun setContent() {
    compose.setContent {
      AppTheme {
        Surface {
          NoOpSettingsContent(
            state = previewSettingsUiState.copy(importConfirmationUri = host.uri),
            onImport = { host.uri = URI },
            onImportConfirm = {
              events += "confirm"
              host.confirmations++
              host.uri = null
            },
            onImportDismiss = {
              events += "dismiss"
              host.dismissals++
              host.uri = null
            },
          )
        }
      }
    }
  }

  private class Host {
    var uri by mutableStateOf<String?>(null)
    var confirmations = 0
    var dismissals = 0
  }

  private companion object {
    const val URI = "content://synthetic/backup"
  }
}
