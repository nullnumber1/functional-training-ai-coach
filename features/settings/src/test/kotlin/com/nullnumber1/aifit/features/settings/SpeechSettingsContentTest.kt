package com.nullnumber1.aifit.features.settings

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.speech.SpeechModel
import com.nullnumber1.aifit.core.ui.R as CoreUiR
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SpeechSettingsContentTest {
  @get:Rule val compose = createComposeRule()
  private val archive = SpeechModel.GigaAmV4.totalBytes

  @Test
  fun `each state renders its message and gates deletion on confirmation`() {
    val events = mutableListOf<String>()
    val screen = setContent(SpeechModelUi.NotInstalled(archive), events)
    compose.onNodeWithText("Not downloaded").assertExists()
    compose.onNodeWithText("247 MB").assertExists()
    val download = downloadLabel()
    compose.onNodeWithTag(SettingsTags.SPEECH_DOWNLOAD).assertExists()
    compose.onNodeWithText(download).performClick()

    screen.speech = SpeechModelUi.Downloading(45_000_000L, archive)
    compose.waitForIdle()
    compose.onNodeWithText("Downloading").assertExists()
    compose.onNodeWithText("45 of 247 MB").assertExists()
    compose.onNodeWithTag(SettingsTags.SPEECH_PROGRESS).assertExists()
    compose.onNodeWithText("Cancel").performClick()

    screen.speech = SpeechModelUi.Installing
    compose.waitForIdle()
    compose.onNodeWithText("Installing").assertExists()
    compose.onNodeWithTag(SettingsTags.SPEECH_PROGRESS).assertExists()

    listOf(
        SpeechFailureUi.Network to "No connection. Try downloading again",
        SpeechFailureUi.Checksum to "The file is damaged. Try downloading again",
        SpeechFailureUi.Storage to "Not enough space on the phone",
      )
      .forEach { (reason, text) ->
        screen.speech = SpeechModelUi.Failed(reason, archive)
        compose.waitForIdle()
        compose.onNodeWithText(text).assertExists()
        compose.onNodeWithText("Recognition model").performClick()
      }

    screen.speech = SpeechModelUi.Ready(248_000_000L)
    compose.waitForIdle()
    compose.onNodeWithText("Installed").assertExists()
    compose.onNodeWithText("248 MB").assertExists()
    compose.onNodeWithText("Delete").assertExists()
    compose.onNodeWithTag(SettingsTags.SPEECH_DELETE).performClick()
    assertEquals(6, events.size)
    compose.onNodeWithText("Delete the speech model?").assertExists()
    compose
      .onNodeWithText("Dictation will not work until the model is downloaded again.")
      .assertExists()
    compose.onNodeWithText("Cancel").performClick()
    compose.onNodeWithText("Delete the speech model?").assertDoesNotExist()
    compose.onNodeWithTag(SettingsTags.SPEECH_DELETE).performClick()
    compose.onNodeWithTag(SettingsTags.SPEECH_DELETE_CONFIRM).performClick()
    assertEquals(
      listOf(
        "download",
        "cancel",
        "download",
        "download",
        "download",
        "delete",
        "dismiss",
        "delete",
        "confirm",
      ),
      events,
    )
  }

  @Test
  fun `waiting state names the connection and offers only Cancel`() {
    val events = mutableListOf<String>()
    setContent(SpeechModelUi.WaitingForConnection, events)

    compose.onNodeWithText("Waiting for a connection").assertExists()
    compose.onNodeWithTag(SettingsTags.SPEECH_DOWNLOAD).assertDoesNotExist()
    compose.onNodeWithTag(SettingsTags.SPEECH_DELETE).assertDoesNotExist()
    compose.onNodeWithText("Cancel").performClick()
    assertEquals(listOf("cancel"), events)
  }

  @Test
  fun `failed state offers deletion with confirmation`() {
    val events = mutableListOf<String>()
    setContent(SpeechModelUi.Failed(SpeechFailureUi.Storage, archive), events)

    compose.onNodeWithText("Not enough space on the phone").assertExists()
    compose.onNodeWithTag(SettingsTags.SPEECH_DELETE).performClick()
    assertEquals(listOf("delete"), events)
    compose.onNodeWithText("Delete the speech model?").assertExists()
  }

  private fun downloadLabel(): String =
    ApplicationProvider.getApplicationContext<Context>()
      .getString(CoreUiR.string.speech_model_download)

  /** The host owns the dialog flag, as the Route does through the ViewModel. */
  private fun setContent(initial: SpeechModelUi, events: MutableList<String>): ScreenState {
    val screen = ScreenState(initial)
    compose.setContent {
      AppTheme {
        Surface {
          SpeechSection(
            speech = screen.speech,
            onDownload = { events += "download" },
            onCancel = { events += "cancel" },
            onDelete = {
              events += "delete"
              screen.confirmDelete = true
            },
            onConfirmDelete = {
              events += "confirm"
              screen.confirmDelete = false
            },
            onDismissDelete = {
              events += "dismiss"
              screen.confirmDelete = false
            },
            confirmDelete = screen.confirmDelete,
          )
        }
      }
    }
    return screen
  }

  private class ScreenState(initial: SpeechModelUi) {
    var speech by mutableStateOf(initial)
    var confirmDelete by mutableStateOf(false)
  }
}
