package com.nullnumber1.aifit.features.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A place whose name matches its type label must not print the same label twice. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
class SettingsPlaceTypeLabelTest {
  @get:Rule val compose = createComposeRule()

  @Test
  @Config(qualifiers = "ru-w411dp-h1800dp-xxhdpi")
  fun `a place named like its Russian type shows the name once`() {
    render(previewSettingsUiState)
    compose.onAllNodesWithText("Зал", useUnmergedTree = true).assertCountEquals(1)
  }

  @Test
  fun `a place named like its English type shows the name once`() {
    render(previewSettingsUiState)
    compose.onAllNodesWithText("Gym", useUnmergedTree = true).assertCountEquals(1)
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h1800dp-xxhdpi")
  fun `a place named differently keeps its Russian type line`() {
    render(
      previewSettingsUiState.copy(places = listOf(Place("home", "Дача", PlaceType.Home))),
    )
    compose.onAllNodesWithText("Дача", useUnmergedTree = true).assertCountEquals(1)
    compose.onAllNodesWithText("Дом", useUnmergedTree = true).assertCountEquals(1)
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h1800dp-xxhdpi")
  fun `a generated-id place stored as Gym shows the Russian gym label`() {
    render(
      previewSettingsUiState.copy(
        places = listOf(Place("5584fbdc-1c2d-4e3f-9a1b-7d8e9f0a1b2c", "Gym", PlaceType.Gym)),
      ),
    )
    compose.onAllNodesWithText("Зал", useUnmergedTree = true).assertCountEquals(1)
    compose.onAllNodesWithText("Gym", useUnmergedTree = true).assertCountEquals(0)
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h1800dp-xxhdpi")
  fun `case and whitespace differences do not bring the type line back`() {
    render(
      previewSettingsUiState.copy(places = listOf(Place("gym", "  зал  ", PlaceType.Gym))),
    )
    compose
      .onAllNodes(hasText("зал", substring = true, ignoreCase = true), useUnmergedTree = true)
      .assertCountEquals(1)
  }

  private fun render(state: SettingsUiState) {
    compose.setContent {
      AppTheme { Surface(Modifier.fillMaxSize()) { NoOpSettingsContent(state = state) } }
    }
    compose.waitForIdle()
  }
}
