package com.nullnumber1.aifit.features.onboarding

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.suggestionsFor
import com.nullnumber1.aifit.core.ui.component.BadgeTone
import com.nullnumber1.aifit.core.ui.component.ChoiceButtonGroup
import com.nullnumber1.aifit.core.ui.component.DictationButton
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.component.StatusBadge
import com.nullnumber1.aifit.core.ui.component.TonalBackground
import com.nullnumber1.aifit.core.ui.component.island.ChoiceRow
import com.nullnumber1.aifit.core.ui.component.island.IslandGroup
import com.nullnumber1.aifit.core.ui.component.island.IslandRow
import com.nullnumber1.aifit.core.ui.component.island.SwitchRow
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
    // The picker is ephemeral UI state: it never reaches the form or storage.
    var pickerPlaceId by remember { mutableStateOf<String?>(null) }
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
              OnboardingStep.Places -> PlacesStep(state.places, onEvent) { pickerPlaceId = it }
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
    val pickerPlace = state.places.firstOrNull { it.id == pickerPlaceId }
    if (pickerPlace != null) {
      EquipmentPickerSheet(
        place = pickerPlace,
        onEvent = onEvent,
        onDismiss = { pickerPlaceId = null },
      )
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

/** F1/F17: one or more places with a type and an inventory are required to continue. */
@Composable
private fun PlacesStep(
  places: List<PlaceDraftUi>,
  onEvent: (OnboardingEvent) -> Unit,
  onPick: (String) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.l)) {
    if (places.isEmpty()) {
      Text(
        stringResource(R.string.onboarding_places_empty),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    places.forEach { place -> PlaceCard(place, onEvent, onPick) }
    Button(
      onClick = { onEvent(OnboardingEvent.AddPlace) },
      modifier = Modifier.fillMaxWidth().testTag(OnboardingPlacesTags.ADD_PLACE),
    ) {
      Icon(Icons.Default.Add, contentDescription = null)
      Text(stringResource(R.string.onboarding_place_add))
    }
  }
}

/**
 * The shared island building blocks of the settings place editor, used without feature coupling.
 */
@Composable
private fun PlaceCard(
  place: PlaceDraftUi,
  onEvent: (OnboardingEvent) -> Unit,
  onPick: (String) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m)) {
    OutlinedTextField(
      value = place.name,
      onValueChange = { onEvent(OnboardingEvent.PlaceName(place.id, it)) },
      label = { Text(stringResource(R.string.onboarding_place_name)) },
      singleLine = true,
      modifier = Modifier.fillMaxWidth().testTag(OnboardingPlacesTags.NAME),
    )
    ChoiceButtonGroup(
      options = PlaceType.entries,
      selected = place.type,
      optionLabel = { stringResource(it.placeLabelRes()) },
      optionDescription = { stringResource(it.placeLabelRes()) },
      onSelect = { onEvent(OnboardingEvent.PlaceTypeChanged(place.id, it)) },
      allowOverflow = false,
    )
    IslandGroup(title = null) {
      row("weather") {
        SwitchRow(
          headline = stringResource(R.string.onboarding_place_weather),
          checked = place.weatherMatters,
          onCheckedChange = { onEvent(OnboardingEvent.PlaceWeatherChanged(place.id, it)) },
        )
      }
    }
    IslandGroup(title = stringResource(R.string.onboarding_place_inventory)) {
      place.inventory.forEach { (ref, status) ->
        row(ref.asText()) {
          val label = ref.label()
          IslandRow(
            headline = label,
            supportingContent = {
              StatusBadge(label = stringResource(status.labelRes()), tone = status.tone())
            },
            modifier = Modifier.testTag(OnboardingPlacesTags.inventoryItem(ref)),
            trailing = {
              IconButton(
                onClick = { onEvent(OnboardingEvent.PlaceEquipmentRemoved(place.id, ref)) },
              ) {
                Icon(
                  Icons.Default.Close,
                  contentDescription = stringResource(R.string.onboarding_place_remove_item, label),
                )
              }
            },
            onClick = {
              val next =
                if (status == EquipmentStatus.Available) EquipmentStatus.Unverified
                else EquipmentStatus.Available
              onEvent(OnboardingEvent.PlaceEquipmentStatus(place.id, ref, next))
            },
          )
        }
      }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
      Button(
        onClick = { onPick(place.id) },
        modifier = Modifier.weight(1f).testTag(OnboardingPlacesTags.ADD_EQUIPMENT),
      ) {
        Text(stringResource(R.string.onboarding_place_add_equipment))
      }
      OutlinedButton(
        onClick = { onEvent(OnboardingEvent.RemovePlace(place.id)) },
        modifier = Modifier.weight(1f),
      ) {
        Text(stringResource(R.string.onboarding_place_remove))
      }
    }
  }
}

/** Suggestions and pool search share the settings sheet's no-partially-expanded contract. */
@Composable
private fun EquipmentPickerSheet(
  place: PlaceDraftUi,
  onEvent: (OnboardingEvent) -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState =
      rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
      ),
  ) {
    var query by remember { mutableStateOf("") }
    Column(
      Modifier.fillMaxWidth()
        .imePadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.m),
      verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
    ) {
      Text(
        stringResource(R.string.onboarding_picker_title),
        style = MaterialTheme.typography.headlineSmall,
      )
      OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        label = { Text(stringResource(R.string.onboarding_picker_search)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag(OnboardingPlacesTags.PICKER_SEARCH),
      )
      if (query.isBlank()) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
          verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
        ) {
          suggestionsFor(place.type).forEach { ref -> PickerChip(place, ref, onEvent) }
        }
      } else {
        val pool =
          Equipment.entries
            .filter { it != Equipment.Bodyweight }
            .map { it to stringResource(it.labelRes()) }
            .filter { (_, label) -> label.contains(query.trim(), ignoreCase = true) }
        IslandGroup(title = null) {
          pool.forEach { (item, label) ->
            row(item.name) {
              IslandRow(
                headline = label,
                onClick = {
                  onEvent(
                    OnboardingEvent.PlaceEquipmentAdded(place.id, EquipmentRef.BuiltIn(item)),
                  )
                },
              )
            }
          }
        }
      }
      Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.onboarding_picker_done))
      }
    }
  }
}

@Composable
private fun PickerChip(
  place: PlaceDraftUi,
  ref: EquipmentRef,
  onEvent: (OnboardingEvent) -> Unit,
) {
  val selected = ref in place.inventory
  val label = ref.label()
  FilterChip(
    selected = selected,
    onClick = { onEvent(OnboardingEvent.PlaceEquipmentAdded(place.id, ref)) },
    label = { Text(label) },
    leadingIcon =
      if (selected) {
        { Icon(Icons.Default.Check, contentDescription = null) }
      } else null,
    colors =
      FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
        selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
      ),
    border =
      FilterChipDefaults.filterChipBorder(
        enabled = true,
        selected = selected,
        borderColor = MaterialTheme.colorScheme.outlineVariant,
        selectedBorderColor = MaterialTheme.colorScheme.onSecondaryContainer,
        borderWidth = AppTheme.spacing.xxs,
        selectedBorderWidth = AppTheme.spacing.xxs,
      ),
    modifier =
      Modifier.heightIn(min = AppTheme.sizes.touchTarget)
        .testTag(OnboardingPlacesTags.pickerItem(ref)),
  )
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

/** Built-ins use the shared catalog names; custom items are managed in Settings. */
@Composable
private fun EquipmentRef.label(): String =
  when (this) {
    is EquipmentRef.BuiltIn -> stringResource(equipment.labelRes())
    is EquipmentRef.Custom -> asText()
  }

private fun EquipmentStatus.tone() =
  when (this) {
    EquipmentStatus.Available -> BadgeTone.Primary
    EquipmentStatus.Missing -> BadgeTone.Neutral
    EquipmentStatus.Unverified -> BadgeTone.Tertiary
  }

@StringRes
private fun PlaceType.placeLabelRes(): Int =
  when (this) {
    PlaceType.Gym -> R.string.onboarding_place_type_gym
    PlaceType.Home -> R.string.onboarding_place_type_home
    PlaceType.Outdoors -> R.string.onboarding_place_type_outdoors
    PlaceType.OutdoorPark -> R.string.onboarding_place_type_outdoor_park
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

internal object OnboardingPlacesTags {
  const val NAME = "onboarding-place-name"
  const val ADD_PLACE = "onboarding-add-place"
  const val ADD_EQUIPMENT = "onboarding-place-add-equipment"
  const val PICKER_SEARCH = "onboarding-picker-search"

  fun inventoryItem(ref: EquipmentRef): String = "onboarding-place-item:${ref.asText()}"

  fun pickerItem(ref: EquipmentRef): String = "onboarding-picker-item:${ref.asText()}"
}

@Preview(name = "Onboarding, coach")
@Composable
private fun OnboardingCoachPreview() {
  val state =
    OnboardingUiState(
      step = OnboardingStep.Coach,
      seed = stringResource(R.string.onboarding_seed_default),
      frequency = 2,
      places =
        listOf(
          PlaceDraftUi(
            id = "home",
            name = "Home",
            type = PlaceType.Home,
            weatherMatters = false,
          ),
        ),
    )
  AppTheme { Surface { OnboardingContent(state, {}, {}, {}) } }
}

@Preview(name = "Onboarding, places")
@Composable
private fun OnboardingPlacesPreview() {
  val state =
    OnboardingUiState(
      step = OnboardingStep.Places,
      seed = stringResource(R.string.onboarding_seed_default),
      frequency = 2,
      places =
        listOf(
          PlaceDraftUi(
            id = "home",
            name = "Home",
            type = PlaceType.Home,
            weatherMatters = false,
            inventory =
              mapOf(
                EquipmentRef.BuiltIn(Equipment.Kettlebell) to EquipmentStatus.Unverified,
              ),
          ),
        ),
    )
  AppTheme { Surface { OnboardingContent(state, {}, {}, {}) } }
}
