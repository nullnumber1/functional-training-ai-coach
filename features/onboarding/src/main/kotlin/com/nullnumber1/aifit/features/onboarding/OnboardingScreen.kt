package com.nullnumber1.aifit.features.onboarding

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/**
 * Entry point used by navigation. The form survives Activity recreation; the connection check and
 * finish callbacks stay no-op until data and AI layers are wired.
 */
@Composable
fun OnboardingScreen(modifier: Modifier = Modifier) {
  val seed = stringResource(R.string.onboarding_seed_default)
  var state by
    rememberSaveable(saver = OnboardingUiStateSaver) { mutableStateOf(initialState(seed)) }
  OnboardingContent(
    state = state,
    onEvent = { event -> state = OnboardingReducer.reduce(state, event) },
    onCheckConnection = {},
    onFinish = {},
    modifier = modifier,
  )
}

private fun initialState(seed: String): OnboardingUiState =
  OnboardingUiState(
    seed = seed,
    equipment = Equipment.entries.associateWith { EquipmentStatus.Unverified },
  )

@Preview
@Composable
private fun OnboardingScreenPreview() {
  AppTheme { Surface { OnboardingScreen() } }
}
