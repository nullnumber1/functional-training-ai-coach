package com.nullnumber1.aifit.features.onboarding

import androidx.annotation.StringRes
import androidx.annotation.VisibleForTesting
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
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
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.FREE_TEXT_MAX_LENGTH
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.component.AppModalBottomSheet
import com.nullnumber1.aifit.core.ui.component.ButtonIconLabel
import com.nullnumber1.aifit.core.ui.component.DictationButton
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.component.FormColumn
import com.nullnumber1.aifit.core.ui.component.FrequencyPicker
import com.nullnumber1.aifit.core.ui.component.ShapedIcon
import com.nullnumber1.aifit.core.ui.component.SpeechDownloadStatus
import com.nullnumber1.aifit.core.ui.component.SpeechModelDownloadStatus
import com.nullnumber1.aifit.core.ui.component.TonalBackground
import com.nullnumber1.aifit.core.ui.component.keepCursorClearOfFades
import com.nullnumber1.aifit.core.ui.component.rememberLimitedInput
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.core.ui.modifier.sheetBottomInset
import com.nullnumber1.aifit.core.ui.place.EquipmentItemUi
import com.nullnumber1.aifit.core.ui.place.EquipmentPickerBody
import com.nullnumber1.aifit.core.ui.place.PlaceDraft
import com.nullnumber1.aifit.core.ui.place.PlaceEditorBody
import com.nullnumber1.aifit.core.ui.place.label
import com.nullnumber1.aifit.core.ui.place.matches
import com.nullnumber1.aifit.core.ui.place.placeSuggestions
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
  /** Download progress of the recognition model; null hides the status under the seed field. */
  speechDownload: SpeechDownloadStatus? = null,
  onRetrySpeechDownload: () -> Unit = {},
  /** Resolved pool from storage; built-ins use UI labels and custom items carry their names. */
  pool: List<EquipmentItemUi> = emptyList(),
  onAddCustom: (String, String) -> Unit = { _, _ -> },
) {
  TonalBackground(modifier.fillMaxSize()) {
    val topInsets =
      Modifier.windowInsetsPadding(
        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
      )
    // The picker is ephemeral UI state: it survives recreation of the screen, but never reaches
    // the form or storage. Both values live in this composition, outside the dialog's own registry.
    var pickerPlaceId by rememberSaveable { mutableStateOf<String?>(null) }
    var pickerQuery by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
      when {
        state.step == OnboardingStep.About ->
          AboutStep(
            seed = state.seed,
            onEvent = onEvent,
            onDictate = onDictate,
            dictationButton = dictationButton,
            speechDownload = speechDownload,
            onRetrySpeechDownload = onRetrySpeechDownload,
            modifier =
              Modifier.weight(1f).fillMaxWidth().then(topInsets).padding(AppTheme.spacing.l),
          )
        // DESIGN.md: the empty step is not inside the step's verticalScroll, so its own content
        // can center and the button stays at the bottom of the available area.
        state.step == OnboardingStep.Places && state.places.isEmpty() ->
          PlacesEmptyStep(
            onEvent,
            Modifier.weight(1f).fillMaxWidth().then(topInsets).padding(AppTheme.spacing.l),
          )
        else -> {
          val scrollState = rememberScrollState()
          FormColumn(
            Modifier.weight(1f)
              .verticalScroll(scrollState)
              .then(
                if (state.step == OnboardingStep.Places) {
                  Modifier.keepCursorClearOfFades(scrollState)
                } else {
                  Modifier
                },
              )
              .fillMaxWidth()
              .then(topInsets)
              .padding(AppTheme.spacing.l),
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.l),
          ) {
            when (state.step) {
              OnboardingStep.Frequency -> FrequencyStep(state.frequency, onEvent)
              OnboardingStep.Places ->
                PlacesStep(
                  state.places,
                  onEvent,
                  pool,
                  onAddCustom,
                  viewportHeight = { scrollState.viewportSize },
                ) { placeId ->
                  pickerQuery = ""
                  pickerPlaceId = placeId
                }
              OnboardingStep.Coach -> CoachStep(state, onEvent, onCheckConnection)
              OnboardingStep.About -> Unit
            }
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
        pool = pool,
        query = pickerQuery,
        onQuery = { pickerQuery = it },
        onEvent = onEvent,
        onAddCustom = onAddCustom,
        onDismiss = {
          pickerPlaceId = null
          pickerQuery = ""
        },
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
  speechDownload: SpeechDownloadStatus?,
  onRetrySpeechDownload: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier,
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
  ) {
    val input =
      rememberLimitedInput(seed, FREE_TEXT_MAX_LENGTH) { onEvent(OnboardingEvent.Seed(it)) }
    OutlinedTextField(
      value = input.value,
      onValueChange = input.onValueChange,
      // The field sits on a TonalBackground patch; a Vibrant secondaryContainer is too light for
      // onSurfaceVariant, so the small label uses onSurface (DESIGN.md, "Color and contrast").
      label = { Text(stringResource(R.string.onboarding_seed_hint)) },
      colors =
        OutlinedTextFieldDefaults.colors(
          focusedLabelColor = MaterialTheme.colorScheme.onSurface,
          unfocusedLabelColor = MaterialTheme.colorScheme.onSurface,
        ),
      trailingIcon =
        if (dictationButton == null) {
          null
        } else {
          { DictationButton(state = dictationButton, onClick = onDictate) }
        },
      modifier = Modifier.fillMaxWidth().weight(1f),
      minLines = 6,
    )
    if (speechDownload != null) {
      SpeechModelDownloadStatus(
        status = speechDownload,
        modifier = Modifier.fillMaxWidth(),
        onRetry = onRetrySpeechDownload,
        onCancel = { onEvent(OnboardingEvent.CancelSpeechDownload) },
      )
    }
  }
}

@Composable
private fun FrequencyStep(frequency: Int?, onEvent: (OnboardingEvent) -> Unit) {
  Column(
    modifier =
      Modifier.fillMaxWidth()
        .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.s),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
  ) {
    Text(
      text = stringResource(R.string.onboarding_frequency_question),
      style = MaterialTheme.typography.bodyLarge,
    )
    FrequencyPicker(
      value = frequency,
      onValueChange = { onEvent(OnboardingEvent.Frequency(it)) },
      optionLabel = { pluralStringResource(R.plurals.onboarding_frequency_option, it, it) },
    )
  }
}

/** F1/F17: one or more places with a type and an inventory are required to continue. */
@Composable
private fun PlacesStep(
  places: List<PlaceDraft>,
  onEvent: (OnboardingEvent) -> Unit,
  pool: List<EquipmentItemUi>,
  onAddCustom: (String, String) -> Unit,
  viewportHeight: () -> Int,
  onPick: (String) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.l)) {
    places.forEach { place -> PlaceCard(place, onEvent, onPick, pool, viewportHeight) }
    Button(
      onClick = { onEvent(OnboardingEvent.AddPlace) },
      modifier = Modifier.fillMaxWidth().testTag(OnboardingPlacesTags.ADD_PLACE),
    ) {
      ButtonIconLabel(
        icon = Icons.Default.Add,
        label = stringResource(R.string.onboarding_place_add),
      )
    }
  }
}

/** DESIGN.md empty state: an anchored, centered message and a full-width action at the bottom. */
@Composable
private fun ColumnScope.PlacesEmptyStep(
  onEvent: (OnboardingEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier, verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.l)) {
    Column(
      Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m, Alignment.CenterVertically),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      ShapedIcon(Icons.Default.LocationOn, size = AppTheme.sizes.emptyStateIcon)
      Text(
        stringResource(R.string.onboarding_places_empty_title),
        style = MaterialTheme.typography.displaySmall,
        textAlign = TextAlign.Center,
      )
      Text(
        stringResource(R.string.onboarding_places_empty_body),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
    }
    Button(
      onClick = { onEvent(OnboardingEvent.AddPlace) },
      modifier =
        Modifier.fillMaxWidth()
          .heightIn(min = AppTheme.sizes.primaryAction)
          .testTag(OnboardingPlacesTags.ADD_PLACE),
    ) {
      ButtonIconLabel(
        icon = Icons.Default.Add,
        label = stringResource(R.string.onboarding_place_add),
      )
    }
  }
}

/** One place rendered entirely with the shared editor used by Settings. */
@Composable
private fun ColumnScope.PlaceCard(
  place: PlaceDraft,
  onEvent: (OnboardingEvent) -> Unit,
  onPick: (String) -> Unit,
  pool: List<EquipmentItemUi>,
  viewportHeight: () -> Int,
) {
  PlaceEditorBody(
    draft = place,
    pool = pool,
    onName = { onEvent(OnboardingEvent.PlaceName(place.id, it)) },
    onNameDone = {},
    onType = { onEvent(OnboardingEvent.PlaceTypeChanged(place.id, it)) },
    onWeather = { onEvent(OnboardingEvent.PlaceWeatherChanged(place.id, it)) },
    onAddEquipment = { onPick(place.id) },
    onRemoveItem = { onEvent(OnboardingEvent.PlaceEquipmentRemoved(place.id, it)) },
    onItemStatus = { ref, status ->
      onEvent(OnboardingEvent.PlaceEquipmentStatus(place.id, ref, status))
    },
    onInventoryNote = { onEvent(OnboardingEvent.PlaceInventoryNote(place.id, it)) },
    // Onboarding stores the whole draft on Finish, so losing focus writes nothing.
    onInventoryNoteDone = {},
    onDelete = { onEvent(OnboardingEvent.RemovePlace(place.id)) },
    onSave = {},
    showSave = false,
    viewportHeight = viewportHeight,
  )
}

/** Suggestions and pool search use the same shared picker body as the settings sheet. */
@VisibleForTesting
@Composable
internal fun EquipmentPickerSheet(
  place: PlaceDraft,
  pool: List<EquipmentItemUi>,
  query: String,
  onQuery: (String) -> Unit,
  onEvent: (OnboardingEvent) -> Unit,
  onAddCustom: (String, String) -> Unit,
  onDismiss: () -> Unit,
) {
  AppModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState =
      rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
      ),
  ) {
    // Search uses the displayed names, so a returning custom item is found by the name it was
    // given; already selected items stay in the results and are rendered as added.
    val labels = poolLabels(pool)
    val results = pool.filter { item -> item.matches(query, labels.getValue(item.ref)) }
    Column(
      Modifier.fillMaxWidth()
        .imePadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.m)
        .sheetBottomInset(),
      verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
    ) {
      Text(
        stringResource(R.string.onboarding_picker_title),
        style = MaterialTheme.typography.headlineSmall,
      )
      EquipmentPickerBody(
        query = query,
        suggestions = placeSuggestions(place.type),
        results = results,
        selected = place.inventory.keys,
        onQuery = onQuery,
        onPick = { onEvent(OnboardingEvent.PlaceEquipmentAdded(place.id, it)) },
        onAddCustom = {
          onAddCustom(place.id, query)
          onQuery("")
        },
        onDone = onDismiss,
      )
    }
  }
}

/** Localized display names of the pool, resolved once so search can use the same labels. */
@Composable
private fun poolLabels(pool: List<EquipmentItemUi>): Map<EquipmentRef, String> {
  val labels = mutableMapOf<EquipmentRef, String>()
  for (item in pool) {
    labels[item.ref] = item.label()
  }
  return labels
}

@Composable
private fun CoachStep(
  state: OnboardingUiState,
  onEvent: (OnboardingEvent) -> Unit,
  onCheckConnection: () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m)) {
    val baseUrl =
      rememberLimitedInput(state.baseUrl, FREE_TEXT_MAX_LENGTH) {
        onEvent(OnboardingEvent.BaseUrl(it))
      }
    val model =
      rememberLimitedInput(state.model, FREE_TEXT_MAX_LENGTH) {
        onEvent(OnboardingEvent.Model(it))
      }
    OutlinedTextField(
      value = baseUrl.value,
      onValueChange = baseUrl.onValueChange,
      label = { Text(stringResource(R.string.onboarding_coach_base_url)) },
      supportingText =
        state.baseUrlError?.let { error -> { Text(stringResource(error.labelRes())) } },
      isError = state.baseUrlError != null,
      modifier = Modifier.fillMaxWidth(),
      singleLine = true,
    )
    OutlinedTextField(
      value = model.value,
      onValueChange = model.onValueChange,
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
  val stepLabel =
    stringResource(
      R.string.onboarding_step_count,
      state.step.ordinal + 1,
      OnboardingStep.entries.size,
    )
  val backLabel = stringResource(R.string.onboarding_back)
  val last = state.step == OnboardingStep.Coach
  val primaryLabel =
    stringResource(if (last) R.string.onboarding_finish else R.string.onboarding_next)
  val labelStyle = MaterialTheme.typography.labelLarge
  val textMeasurer = rememberTextMeasurer()
  val density = LocalDensity.current
  val layoutDirection = LocalLayoutDirection.current
  val buttonHorizontalPadding =
    ButtonDefaults.ContentPadding.calculateStartPadding(layoutDirection) +
      ButtonDefaults.ContentPadding.calculateEndPadding(layoutDirection)
  val gap = AppTheme.spacing.s
  val backButton: @Composable (Modifier) -> Unit = { buttonModifier ->
    OutlinedButton(
      onClick = { onEvent(OnboardingEvent.Back) },
      enabled = state.step != OnboardingStep.About,
      modifier = buttonModifier.heightIn(min = AppTheme.sizes.touchTarget),
    ) {
      Text(backLabel)
    }
  }
  val primaryButton: @Composable (Modifier) -> Unit = { buttonModifier ->
    Button(
      onClick =
        if (last) onFinish
        else {
          { onEvent(OnboardingEvent.Next) }
        },
      enabled = if (last) !state.saving else state.canContinue,
      modifier = buttonModifier.heightIn(min = AppTheme.sizes.primaryAction),
    ) {
      if (last && state.saving) {
        LoadingIndicator()
      } else {
        Text(primaryLabel)
      }
    }
  }
  val measureWidth = { text: String ->
    with(density) { textMeasurer.measure(text, labelStyle).size.width.toDp() }
  }
  BoxWithConstraints(
    modifier
      .fillMaxWidth()
      .padding(
        horizontal = AppTheme.spacing.l,
        vertical = AppTheme.spacing.m,
      ),
  ) {
    val stepWidth = measureWidth(stepLabel)
    val backWidth =
      maxOf(ButtonDefaults.MinWidth, measureWidth(backLabel) + buttonHorizontalPadding)
    val primaryWidth =
      if (last && state.saving) {
        ButtonDefaults.MinWidth + buttonHorizontalPadding
      } else {
        maxOf(ButtonDefaults.MinWidth, measureWidth(primaryLabel) + buttonHorizontalPadding)
      }
    when {
      stepWidth + backWidth + primaryWidth + gap * 2 <= maxWidth ->
        Row(
          Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
          Text(stepLabel, style = labelStyle, modifier = Modifier.weight(1f))
          backButton(Modifier)
          primaryButton(Modifier)
        }
      backWidth + primaryWidth + gap <= maxWidth ->
        Column(
          Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(gap),
        ) {
          Text(stepLabel, style = labelStyle)
          Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(gap, Alignment.End),
          ) {
            backButton(Modifier)
            primaryButton(Modifier)
          }
        }
      else ->
        Column(
          Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(gap),
        ) {
          Text(stepLabel, style = labelStyle)
          backButton(Modifier.fillMaxWidth())
          primaryButton(Modifier.fillMaxWidth())
        }
    }
  }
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
  const val ADD_PLACE = "onboarding-add-place"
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
          PlaceDraft(id = "home", name = "Home", type = PlaceType.Home, weatherMatters = false),
        ),
    )
  AppTheme { Surface { OnboardingContent(state, {}, {}, {}) } }
}

@Preview(name = "Onboarding, places empty")
@Composable
private fun OnboardingPlacesEmptyPreview() {
  AppTheme {
    Surface {
      OnboardingContent(OnboardingUiState(step = OnboardingStep.Places), {}, {}, {})
    }
  }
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
          PlaceDraft(
            id = "home",
            name = "Home",
            type = PlaceType.Home,
            weatherMatters = false,
            inventory =
              mapOf(EquipmentRef.BuiltIn(Equipment.Kettlebell) to EquipmentStatus.Unverified),
          ),
        ),
    )
  AppTheme { Surface { OnboardingContent(state, {}, {}, {}) } }
}
