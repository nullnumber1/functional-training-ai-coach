package com.nullnumber1.aifit.features.settings.sheet

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.R as CoreUiR
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.settings.R as SettingsR
import com.nullnumber1.aifit.features.settings.vm.SettingsDictationMessage
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SeedSheetTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `idle dictation button in the seed field calls the handler`() {
    var dictations = 0
    compose.setContent {
      AppTheme {
        Surface {
          SeedSheetContent(
            value = "before",
            onValueChange = {},
            onSave = {},
            onDictate = { dictations++ },
            dictationButton = DictationButtonState.Idle,
          )
        }
      }
    }

    val start =
      ApplicationProvider.getApplicationContext<Context>()
        .getString(CoreUiR.string.dictation_button_start)
    compose
      .onNodeWithContentDescription(start)
      .assertIsDisplayed()
      .assertHasClickAction()
      .performClick()

    assertEquals(1, dictations)
  }

  @Test
  fun `seed field shows the shared length limit`() {
    val value = "before"
    compose.setContent {
      AppTheme { Surface { SeedSheetContent(value, {}, {}) } }
    }

    val counter =
      ApplicationProvider.getApplicationContext<Context>()
        .resources
        .getQuantityString(
          SettingsR.plurals.settings_sheet_seed_length,
          value.length,
          value.length,
          2_000,
        )
    compose.onNodeWithText(counter).assertExists()
  }

  @Test
  fun `failed download message is visible on the seed sheet and retry is clickable`() {
    val messages = MutableStateFlow<SettingsDictationMessage?>(null)
    var retries = 0
    compose.setContent {
      AppTheme {
        Surface {
          SeedSheetContent(
            value = "before",
            onValueChange = {},
            onSave = {},
            messages = messages,
            canRetryDownload = true,
            onDictationRetry = { retries++ },
          )
        }
      }
    }
    val context = ApplicationProvider.getApplicationContext<Context>()
    val failed = context.getString(SettingsR.string.settings_sheet_dictation_download_failed)
    val retry = context.getString(SettingsR.string.settings_sheet_dictation_retry)

    compose.runOnIdle { messages.value = SettingsDictationMessage.ModelDownloadFailed }

    compose.onNodeWithText(failed).assertIsDisplayed()
    compose.onNodeWithText(retry).performClick()
    assertEquals(1, retries)
  }
}
