package com.nullnumber1.aifit.features.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.data.inventory.DefaultInventory
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/** Synthetic state for the navigation entry point and the composable previews. */
internal val previewSettingsUiState =
  SettingsUiState(
    baseUrl = "https://ai.invalid/v1",
    model = "coach-1",
    hasKey = true,
    tokenBudget = 16_000,
    connection = ConnectionUi.Ok,
    seedPreview = "I train three times a week.\nDeadlift is my favourite lift.\nI sleep badly.",
    frequency = 2,
    equipmentSummary = EquipmentSummary(11, 2, 4),
    places =
      listOf(
        Place(
          id = DefaultInventory.GYM_ID,
          name = DefaultInventory.GYM_NAME,
          type = PlaceType.Gym,
          inventory =
            DefaultInventory.statuses.mapKeys { (equipment, _) -> EquipmentRef.BuiltIn(equipment) },
        ),
      ),
    carriedCount = 2,
    themeMode = ThemeModeUi.System,
    pureBlack = false,
    dynamicColor = false,
    palette = PaletteUi.Classic,
    busy = false,
    message = null,
  )

/** Entry point used by navigation: shows the sample state until a host supplies callbacks. */
@Composable
fun SettingsScreen(modifier: Modifier = Modifier) {
  NoOpSettingsContent(state = previewSettingsUiState, modifier = modifier.fillMaxSize())
}

@Preview
@Composable
private fun SettingsScreenPreview() {
  AppTheme { Surface { SettingsScreen() } }
}
