package com.nullnumber1.aifit.features.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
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
@Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
class SettingsContentCallbacksTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `every row reports its own callback`() {
    val events = mutableListOf<String>()
    setContent(previewSettingsUiState, events)

    listOf(
        "Base URL",
        "Model",
        "API key",
        "Context budget",
        "Test connection",
        "Seed",
        "3 per week",
        "Add place",
        "Carried equipment",
        "Dark",
        "Pure black",
        "Dynamic color",
        "Export to file",
        "Import from file",
      )
      .forEach { compose.onNodeWithText(it).performScrollTo().performClick() }

    assertEquals(
      listOf(
        "baseUrl",
        "model",
        "key",
        "budget",
        "check",
        "seed",
        "frequency 3",
        "addPlace",
        "carried",
        "theme Dark",
        "pureBlack true",
        "dynamicColor true",
        "export",
        "import",
      ),
      events,
    )
  }

  @Test
  fun `language choice reports its own callback`() {
    var selected: AppLocaleUi? = null
    compose.setContent {
      AppTheme {
        Surface {
          NoOpSettingsContent(state = previewSettingsUiState, onLanguage = { selected = it })
        }
      }
    }

    compose.onNodeWithText("Русский").performScrollTo().performClick()
    assertEquals(AppLocaleUi.Russian, selected)
  }

  @Test
  fun `busy shows the wavy indicator and the check shows the loading indicator`() {
    setContent(previewSettingsUiState.copy(busy = true, connection = ConnectionUi.Checking))

    compose.onNodeWithTag(SettingsTags.BUSY).assertExists()
    compose.onNodeWithTag(SettingsTags.CHECKING, useUnmergedTree = true).assertExists()
  }

  @Test
  fun `idle screen has neither indicator`() {
    setContent(previewSettingsUiState.copy(busy = false, connection = ConnectionUi.Idle))

    compose.onNodeWithTag(SettingsTags.BUSY).assertDoesNotExist()
    compose.onNodeWithTag(SettingsTags.CHECKING, useUnmergedTree = true).assertDoesNotExist()
  }

  @Test
  fun `failed connection shows the failure on the row`() {
    setContent(
      previewSettingsUiState.copy(
        connection = ConnectionUi.Failed(ConnectionFailureUi.Unauthorized),
      ),
    )

    compose.onNodeWithText("Unauthorized", useUnmergedTree = true).assertExists()
  }

  private fun setContent(state: SettingsUiState, events: MutableList<String> = mutableListOf()) {
    compose.setContent {
      AppTheme {
        Surface {
          NoOpSettingsContent(
            state = state,
            modifier = Modifier.fillMaxSize(),
            onEditBaseUrl = { events += "baseUrl" },
            onEditModel = { events += "model" },
            onEditKey = { events += "key" },
            onEditBudget = { events += "budget" },
            onCheckConnection = { events += "check" },
            onEditSeed = { events += "seed" },
            onFrequency = { events += "frequency $it" },
            onEditEquipment = { events += "equipment" },
            onAddPlace = { events += "addPlace" },
            onOpenCarried = { events += "carried" },
            onThemeMode = { events += "theme $it" },
            onPureBlack = { events += "pureBlack $it" },
            onDynamicColor = { events += "dynamicColor $it" },
            onExport = { events += "export" },
            onImport = { events += "import" },
          )
        }
      }
    }
  }
}
