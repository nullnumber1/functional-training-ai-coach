package com.nullnumber1.aifit.features.settings

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.speech.SpeechModel
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
class SpeechStorageFailureContentTest {
  @get:Rule val compose = createComposeRule()

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `english storage message states the bytes to free and wraps between words`() {
    showFailure()

    compose
      .onNodeWithText("Not enough space on the phone. Free 420 MB and try again.")
      .assertExists()
    compose.assertNoMidWordLineBreaks()
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `russian storage message states the bytes to free and wraps between words`() {
    showFailure()

    compose
      .onNodeWithText("Недостаточно места на телефоне. Освободите 420 МБ и повторите попытку.")
      .assertExists()
    compose.assertNoMidWordLineBreaks()
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `a sub-megabyte deficit is shown as one megabyte`() {
    showFailure(300_000L)

    compose.onNodeWithText("Not enough space on the phone. Free 1 MB and try again.").assertExists()
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `a deficit just over a megabyte rounds up to the next one`() {
    showFailure(420_000_001L)

    compose
      .onNodeWithText("Not enough space on the phone. Free 421 MB and try again.")
      .assertExists()
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `a fractional deficit rounds up in russian too`() {
    showFailure(420_000_001L)

    compose
      .onNodeWithText("Недостаточно места на телефоне. Освободите 421 МБ и повторите попытку.")
      .assertExists()
  }

  private fun showFailure(bytesToFree: Long = 420_000_000L) {
    compose.setContent {
      AppTheme {
        Surface {
          SpeechSection(
            speech =
              SpeechModelUi.Failed(
                SpeechFailureUi.Storage,
                SpeechModel.GigaAmV4.totalBytes,
                bytesToFree,
              ),
            onDownload = {},
            onCancel = {},
            onDelete = {},
            onConfirmDelete = {},
            onDismissDelete = {},
          )
        }
      }
    }
    compose.waitForIdle()
  }
}
