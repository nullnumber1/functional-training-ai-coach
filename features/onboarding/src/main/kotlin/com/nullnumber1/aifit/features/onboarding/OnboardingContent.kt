package com.nullnumber1.aifit.features.onboarding

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.ui.component.DictationButton
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.component.TonalBackground
import com.nullnumber1.aifit.core.ui.component.island.ChoiceRow
import com.nullnumber1.aifit.core.ui.component.island.IslandGroup
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/** Stateless first-run flow. The host owns [state] and reacts to the callbacks. */
@Composable
fun OnboardingContent(
  state: OnboardingUiState,
  onEvent: (OnboardingEvent) -> Unit,
  onCheckConnection: () -> Unit,
  onFinish: () -> Unit,
  modifier: Modifier = Modifier,
  onDictate: () -> Unit = {},
  dictationButton: DictationButtonState? = null,
) {
  TonalBackground(modifier.fillMaxSize()) {
    val topInsets =
      Modifier.windowInsetsPadding(
        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
      )
    Column(Modifier.fillMaxSize()) {
      when (state.step) {
        OnboardingStep.About ->
          AboutStep(
            state.seed,
            onEvent,
            onDictate,
            dictationButton,
            Modifier.weight(1f).fillMaxWidth().then(topInsets).padding(AppTheme.spacing.l),
          )
        else ->
          Column(
            Modifier.weight(1f)
              .verticalScroll(rememberScrollState())
              .fillMaxWidth()
              .then(topInsets)
              .padding(AppTheme.spacing.l),
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.l),
          ) {
            when (state.step) {
              OnboardingStep.Frequency -> FrequencyStep(state.frequency, onEvent)
              OnboardingStep.Equipment -> EquipmentStep(state.equipment, onEvent)
              OnboardingStep.Coach -> CoachStep(state, onEvent, onCheckConnection)
              OnboardingStep.About -> Unit
            }
          }
      }
      Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainer) {
        Footer(
          state,
          onEvent,
          onFinish,
          Modifier.windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
          ),
        )
      }
    }
  }
}

@Composable
private fun ColumnScope.AboutStep(
  seed: String,
  onEvent: (OnboardingEvent) -> Unit,
  onDictate: () -> Unit,
  dictationButton: DictationButtonState?,
  modifier: Modifier = Modifier,
) {
  OutlinedTextField(
    value = seed,
    onValueChange = { onEvent(OnboardingEvent.Seed(it)) },
    label = { Text(stringResource(R.string.onboarding_seed_hint)) },
    trailingIcon =
      if (dictationButton == null) {
        null
      } else {
        { DictationButton(state = dictationButton, onClick = onDictate) }
      },
    modifier = modifier.fillMaxWidth(),
    minLines = 6,
  )
}

@Composable
private fun FrequencyStep(frequency: Int?, onEvent: (OnboardingEvent) -> Unit) {
  val options = listOf(1, 2, 3)
  ChoiceRow(
    headline = stringResource(R.string.onboarding_frequency_question),
    options = options,
    selected = frequency,
    optionLabel = { pluralStringResource(R.plurals.onboarding_frequency_option, it, it) },
    onSelect = { onEvent(OnboardingEvent.Frequency(it)) },
  )
}

@Composable
private fun EquipmentStep(
  equipment: Map<Equipment, EquipmentStatus>,
  onEvent: (OnboardingEvent) -> Unit,
) {
  IslandGroup(title = stringResource(R.string.onboarding_equipment_title)) {
    // Bodyweight is always available: no choice to make, as in the settings sheet.
    Equipment.entries
      .filter { it != Equipment.Bodyweight }
      .forEach { item ->
        row(key = item) {
          ChoiceRow(
            headline = stringResource(item.labelRes()),
            options = EquipmentStatus.entries,
            selected = equipment[item] ?: EquipmentStatus.Unverified,
            optionLabel = { stringResource(it.onboardingLabelRes()) },
            onSelect = { status -> onEvent(OnboardingEvent.EquipmentStatus(item, status)) },
          )
        }
      }
  }
}

@Composable
private fun CoachStep(
  state: OnboardingUiState,
  onEvent: (OnboardingEvent) -> Unit,
  onCheckConnection: () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m)) {
    OutlinedTextField(
      value = state.baseUrl,
      onValueChange = { onEvent(OnboardingEvent.BaseUrl(it)) },
      label = { Text(stringResource(R.string.onboarding_coach_base_url)) },
      supportingText =
        state.baseUrlError?.let { error -> { Text(stringResource(error.labelRes())) } },
      isError = state.baseUrlError != null,
      modifier = Modifier.fillMaxWidth(),
      singleLine = true,
    )
    OutlinedTextField(
      value = state.model,
      onValueChange = { onEvent(OnboardingEvent.Model(it)) },
      label = { Text(stringResource(R.string.onboarding_coach_model)) },
      modifier = Modifier.fillMaxWidth(),
      singleLine = true,
    )
    ApiKeyField(state, onEvent)
    Button(
      onClick = onCheckConnection,
      enabled = state.aiReady && state.connection !is ConnectionCheckUi.Checking,
      modifier = Modifier.fillMaxWidth().heightIn(min = AppTheme.sizes.touchTarget),
    ) {
      Text(stringResource(R.string.onboarding_coach_test_connection))
    }
    ConnectionResult(state.connection)
    if (!state.aiReady) {
      Text(
        stringResource(R.string.onboarding_coach_ai_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun ApiKeyField(state: OnboardingUiState, onEvent: (OnboardingEvent) -> Unit) {
  val iconDescription =
    stringResource(
      if (state.keyVisible) R.string.onboarding_coach_hide_key
      else R.string.onboarding_coach_show_key,
    )
  OutlinedTextField(
    value = state.apiKey,
    onValueChange = { onEvent(OnboardingEvent.ApiKey(it)) },
    label = { Text(stringResource(R.string.onboarding_coach_api_key)) },
    modifier = Modifier.fillMaxWidth(),
    singleLine = true,
    visualTransformation =
      if (state.keyVisible) {
        // UDF fields need the value overload; OutputTransformation requires a TextFieldState.
        @Suppress("DEPRECATION") VisualTransformation.None
      } else {
        // Same reason: the ticket requires PasswordVisualTransformation for the API key.
        @Suppress("DEPRECATION") PasswordVisualTransformation()
      },
    trailingIcon = {
      IconButton(
        onClick = { onEvent(OnboardingEvent.ToggleKeyVisible) },
        modifier =
          Modifier.size(AppTheme.sizes.touchTarget).semantics {
            contentDescription = iconDescription
          },
      ) {
        Icon(
          painterResource(
            if (state.keyVisible) R.drawable.ic_visibility_off else R.drawable.ic_visibility,
          ),
          contentDescription = null,
        )
      }
    },
  )
}

@Composable
private fun ConnectionResult(connection: ConnectionCheckUi) {
  when (connection) {
    ConnectionCheckUi.Idle -> Unit
    ConnectionCheckUi.Checking -> LoadingIndicator()
    ConnectionCheckUi.Ok ->
      Text(
        stringResource(R.string.onboarding_coach_connected),
        color = MaterialTheme.colorScheme.primary,
      )
    is ConnectionCheckUi.Failed ->
      Text(stringResource(connection.kind.messageRes()), color = MaterialTheme.colorScheme.error)
  }
}

@Composable
private fun Footer(
  state: OnboardingUiState,
  onEvent: (OnboardingEvent) -> Unit,
  onFinish: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier
      .fillMaxWidth()
      .padding(
        horizontal = AppTheme.spacing.l,
        vertical = AppTheme.spacing.m,
      ),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
  ) {
    Text(
      stringResource(
        R.string.onboarding_step_count,
        state.step.ordinal + 1,
        OnboardingStep.entries.size,
      ),
      style = MaterialTheme.typography.labelLarge,
      modifier = Modifier.weight(1f),
    )
    OutlinedButton(
      onClick = { onEvent(OnboardingEvent.Back) },
      enabled = state.step != OnboardingStep.About,
      modifier = Modifier.heightIn(min = AppTheme.sizes.touchTarget),
    ) {
      Text(stringResource(R.string.onboarding_back))
    }
    val last = state.step == OnboardingStep.Coach
    Button(
      onClick =
        if (last) onFinish
        else {
          { onEvent(OnboardingEvent.Next) }
        },
      enabled = if (last) !state.saving else state.canContinue,
      modifier = Modifier.heightIn(min = AppTheme.sizes.primaryAction),
    ) {
      if (last && state.saving) {
        LoadingIndicator()
      } else {
        Text(
          stringResource(
            if (last) R.string.onboarding_finish else R.string.onboarding_next,
          ),
        )
      }
    }
  }
}

/** Short onboarding labels keep the choice chips readable at large fonts. */
@StringRes
private fun EquipmentStatus.onboardingLabelRes(): Int =
  when (this) {
    EquipmentStatus.Available -> R.string.onboarding_equipment_status_available
    EquipmentStatus.Missing -> R.string.onboarding_equipment_status_missing
    EquipmentStatus.Unverified -> R.string.onboarding_equipment_status_unverified
  }

@StringRes
private fun ConnectionFailure.messageRes(): Int =
  when (this) {
    ConnectionFailure.Offline -> R.string.onboarding_connection_offline
    ConnectionFailure.Timeout -> R.string.onboarding_connection_timeout
    ConnectionFailure.Unauthorized -> R.string.onboarding_connection_unauthorized
    ConnectionFailure.RateLimited -> R.string.onboarding_connection_rate_limited
    ConnectionFailure.Rejected -> R.string.onboarding_connection_rejected
    ConnectionFailure.Server -> R.string.onboarding_connection_server
    ConnectionFailure.InvalidAnswer -> R.string.onboarding_connection_invalid_answer
  }

@Preview(name = "Onboarding, coach")
@Composable
private fun OnboardingCoachPreview() {
  val state =
    OnboardingUiState(
      step = OnboardingStep.Coach,
      seed = "Former CrossFit athlete, goals: endurance and strength.",
      frequency = 2,
      equipment = Equipment.entries.associateWith { EquipmentStatus.Unverified },
    )
  AppTheme { Surface { OnboardingContent(state, {}, {}, {}) } }
}
