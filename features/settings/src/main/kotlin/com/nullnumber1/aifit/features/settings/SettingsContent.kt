package com.nullnumber1.aifit.features.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.em
import com.nullnumber1.aifit.core.data.inventory.DefaultInventory
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.speech.SpeechModel
import com.nullnumber1.aifit.core.ui.R as CoreUiR
import com.nullnumber1.aifit.core.ui.component.AppIcons
import com.nullnumber1.aifit.core.ui.component.BadgeTone
import com.nullnumber1.aifit.core.ui.component.StatusBadge
import com.nullnumber1.aifit.core.ui.component.TonalBackground
import com.nullnumber1.aifit.core.ui.component.entrance
import com.nullnumber1.aifit.core.ui.component.island.ChoiceRow
import com.nullnumber1.aifit.core.ui.component.island.IslandGroup
import com.nullnumber1.aifit.core.ui.component.island.IslandRow
import com.nullnumber1.aifit.core.ui.component.island.SwitchRow
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.settings.sheet.PaletteSwatch
import com.nullnumber1.aifit.features.settings.sheet.labelRes
import java.text.NumberFormat

/**
 * Stateless settings screen (F14). The host owns [state] and handles every edit; the connection
 * result sits on the right of the Test connection row, and [state.message] is a one-shot snackbar.
 */
@Composable
fun SettingsContent(
  state: SettingsUiState,
  onEditBaseUrl: () -> Unit,
  onEditModel: () -> Unit,
  onEditKey: () -> Unit,
  onEditBudget: () -> Unit,
  onCheckConnection: () -> Unit,
  onEditSeed: () -> Unit,
  onFrequency: (Int) -> Unit,
  onThemeMode: (ThemeModeUi) -> Unit,
  onPalette: () -> Unit,
  onPureBlack: (Boolean) -> Unit,
  onDynamicColor: (Boolean) -> Unit,
  onExport: () -> Unit,
  onImport: () -> Unit,
  onSources: () -> Unit,
  onMessageShown: () -> Unit,
  modifier: Modifier = Modifier,
  onSpeechDownload: () -> Unit = {},
  onSpeechCancel: () -> Unit = {},
  onSpeechDelete: () -> Unit = {},
  onSpeechDeleteConfirm: () -> Unit = {},
  onSpeechDeleteDismiss: () -> Unit = {},
  speechDeleteConfirmation: Boolean = false,
  onImportConfirm: () -> Unit = {},
  onImportDismiss: () -> Unit = {},
  onLanguage: (AppLocaleUi) -> Unit = {},
  onAddPlace: () -> Unit = {},
  onOpenPlace: (String) -> Unit = {},
  onOpenCarried: () -> Unit = {},
) {
  val snackbarHostState = remember { SnackbarHostState() }
  val locale = LocalConfiguration.current.locales[0]
  val budget =
    remember(state.tokenBudget, locale) {
      NumberFormat.getIntegerInstance(locale).format(state.tokenBudget)
    }
  val messageText = state.message?.text()
  LaunchedEffect(state.message) {
    if (messageText != null) {
      snackbarHostState.showSnackbar(message = messageText)
      onMessageShown()
    }
  }
  val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
  TonalBackground(modifier = modifier.fillMaxSize()) {
    Scaffold(
      modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
      containerColor = Color.Transparent,
      topBar = {
        Column {
          LargeFlexibleTopAppBar(
            title = { Text(text = stringResource(R.string.settings_title)) },
            subtitle = { Text(text = stringResource(R.string.settings_placeholder)) },
            colors =
              TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
              ),
            scrollBehavior = scrollBehavior,
          )
          if (state.busy) {
            LinearWavyProgressIndicator(
              modifier =
                Modifier.fillMaxWidth()
                  .padding(horizontal = AppTheme.spacing.l)
                  .testTag(SettingsTags.BUSY),
            )
          }
        }
      },
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { contentPadding ->
      Column(
        modifier =
          Modifier.verticalScroll(rememberScrollState())
            .padding(contentPadding)
            .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.m)
            .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xl),
      ) {
        IslandGroup(
          title = stringResource(R.string.settings_coach),
          modifier = Modifier.entrance(0),
        ) {
          // The endpoint and the model are the information itself: they get the full row width so
          // every character stays readable and a wrap lands on a slash or a hyphen, not in a word.
          contentRow("base-url") {
            SettingsValueRow(
              label = stringResource(R.string.settings_base_url),
              icon = Icons.Default.Place,
              value = state.baseUrl.ifEmpty { stringResource(R.string.settings_not_set) },
              onClick = onEditBaseUrl,
            )
          }
          contentRow("model") {
            SettingsValueRow(
              label = stringResource(R.string.settings_model),
              icon = Icons.Default.Face,
              value = state.model.ifEmpty { stringResource(R.string.settings_not_set) },
              onClick = onEditModel,
            )
          }
          row("key") {
            IslandRow(
              headline = stringResource(R.string.settings_api_key),
              leading = Icons.Default.Lock,
              supporting =
                stringResource(
                  if (state.hasKey) R.string.settings_saved else R.string.settings_not_set,
                ),
              onClick = onEditKey,
            )
          }
          row("budget") {
            IslandRow(
              headline = stringResource(R.string.settings_budget),
              leading = Icons.Default.Info,
              supporting =
                pluralStringResource(
                  R.plurals.settings_budget,
                  state.tokenBudget,
                  budget,
                ),
              onClick = onEditBudget,
            )
          }
          row("connection") {
            IslandRow(
              headline = stringResource(R.string.settings_test_connection),
              leading = Icons.Default.Refresh,
              trailing = { ConnectionTrailing(state.connection) },
              onClick = onCheckConnection,
              avoidCrowdedTrailing = true,
            )
          }
        }
        IslandGroup(
          title = stringResource(R.string.settings_about_you),
          modifier = Modifier.entrance(1),
        ) {
          row("seed") {
            IslandRow(
              headline = stringResource(R.string.settings_seed),
              leading = Icons.Default.Person,
              supporting =
                state.seedPreview.trim().ifEmpty { stringResource(R.string.settings_not_set) },
              onClick = onEditSeed,
              supportingMaxLines = 1,
            )
          }
          row("frequency") {
            ChoiceRow(
              headline = stringResource(R.string.settings_frequency),
              options = listOf(1, 2, 3),
              selected = state.frequency,
              optionLabel = { pluralStringResource(R.plurals.settings_frequency_option, it, it) },
              onSelect = onFrequency,
            )
          }
        }
        PlacesSection(
          state = state,
          onAddPlace = onAddPlace,
          onOpenPlace = onOpenPlace,
          onOpenCarried = onOpenCarried,
          modifier = Modifier.entrance(2),
        )
        IslandGroup(
          title = stringResource(R.string.settings_appearance),
          modifier = Modifier.entrance(3),
        ) {
          row("theme") {
            ChoiceRow(
              headline = stringResource(R.string.settings_theme),
              options = ThemeModeUi.entries,
              selected = state.themeMode,
              optionLabel = { stringResource(it.labelRes()) },
              onSelect = onThemeMode,
            )
          }
          row("language") { LanguageRow(state.appLocale, onLanguage) }
          row("palette") {
            IslandRow(
              headline = stringResource(R.string.settings_color_palette),
              supporting =
                if (state.dynamicColor) {
                  stringResource(R.string.settings_palette_dynamic_support)
                } else {
                  stringResource(state.palette.labelRes())
                },
              leadingContent = { PaletteSwatch(state.palette) },
              modifier = if (state.dynamicColor) Modifier.alpha(DISABLED_ALPHA) else Modifier,
              onClick = if (state.dynamicColor) null else onPalette,
            )
          }
          row("pure-black") {
            SwitchRow(
              headline = stringResource(R.string.settings_pure_black),
              supporting = stringResource(R.string.settings_pure_black_support),
              checked = state.pureBlack,
              onCheckedChange = onPureBlack,
            )
          }
          row("dynamic-color") {
            SwitchRow(
              headline = stringResource(R.string.settings_dynamic_color),
              checked = state.dynamicColor,
              onCheckedChange = onDynamicColor,
            )
          }
        }
        SpeechSection(
          speech = state.speech,
          onDownload = onSpeechDownload,
          onCancel = onSpeechCancel,
          onDelete = onSpeechDelete,
          onConfirmDelete = onSpeechDeleteConfirm,
          onDismissDelete = onSpeechDeleteDismiss,
          confirmDelete = speechDeleteConfirmation,
          modifier = Modifier.entrance(4),
        )
        IslandGroup(
          title = stringResource(R.string.settings_data),
          modifier = Modifier.entrance(5),
        ) {
          row("export") {
            IslandRow(
              headline = stringResource(R.string.settings_export),
              leading = Icons.AutoMirrored.Filled.ExitToApp,
              onClick = onExport,
            )
          }
          row("import") {
            IslandRow(
              headline = stringResource(R.string.settings_import),
              leading = Icons.Default.Add,
              supporting = stringResource(R.string.settings_import_support),
              onClick = onImport,
            )
          }
          row("sources") {
            IslandRow(
              headline = stringResource(R.string.settings_sources),
              leading = Icons.Default.Info,
              onClick = onSources,
            )
          }
        }
      }
    }
  }
  ImportReplaceDialog(
    selectedUri = state.importConfirmationUri,
    onConfirm = onImportConfirm,
    onDismiss = onImportDismiss,
  )
}

/**
 * A settings value that owns the whole row width, so a long identifier wraps without splitting
 * words.
 */
@Composable
private fun SettingsValueRow(
  label: String,
  icon: ImageVector,
  value: String,
  onClick: () -> Unit,
) {
  Column(
    Modifier.clickable { onClick() }.fillMaxWidth().heightIn(min = AppTheme.sizes.touchTarget),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(text = label, style = MaterialTheme.typography.bodyLarge)
    }
    Text(
      text = value,
      // Tighter tracking keeps a long endpoint's slash-delimited parts on one line at a large font.
      style = MaterialTheme.typography.bodyMedium.copy(letterSpacing = (-0.08).em),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/** One island for the speech model (F14): a download, its progress, or a confirmed delete. */
@Composable
internal fun SpeechSection(
  speech: SpeechModelUi,
  onDownload: () -> Unit,
  onCancel: () -> Unit,
  onDelete: () -> Unit,
  onConfirmDelete: () -> Unit,
  onDismissDelete: () -> Unit,
  modifier: Modifier = Modifier,
  confirmDelete: Boolean = false,
) {
  val headline = stringResource(R.string.settings_speech_model)
  IslandGroup(title = stringResource(R.string.settings_speech), modifier = modifier) {
    row("speech") {
      when (speech) {
        is SpeechModelUi.NotInstalled ->
          IslandRow(
            headline = headline,
            leading = AppIcons.Mic,
            supportingContent = {
              SpeechStatus(
                stringResource(R.string.settings_speech_not_installed),
                pluralStringResource(
                  R.plurals.settings_speech_size,
                  speech.bytes.toMegabytes(),
                  speech.bytes.toMegabytes(),
                ),
              )
            },
            trailing = {
              TextButton(
                onClick = onDownload,
                modifier =
                  Modifier.heightIn(min = AppTheme.sizes.touchTarget)
                    .testTag(SettingsTags.SPEECH_DOWNLOAD),
              ) {
                Text(stringResource(CoreUiR.string.speech_model_download))
              }
            },
            avoidCrowdedTrailing = true,
          )
        is SpeechModelUi.Downloading -> {
          val progress =
            (speech.downloadedBytes.toFloat() / speech.totalBytes.coerceAtLeast(1L)).coerceIn(
              0f,
              1f,
            )
          IslandRow(
            headline = headline,
            leading = AppIcons.Mic,
            supportingContent = {
              SpeechStatus(
                stringResource(R.string.settings_speech_downloading),
                stringResource(
                  R.string.settings_speech_download_progress,
                  speech.downloadedBytes.toMegabytes(),
                  speech.totalBytes.toMegabytes(),
                ),
              )
              LinearWavyProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().testTag(SettingsTags.SPEECH_PROGRESS),
              )
            },
            trailing = {
              TextButton(
                onClick = onCancel,
                modifier = Modifier.heightIn(min = AppTheme.sizes.touchTarget),
              ) {
                Text(stringResource(R.string.settings_speech_cancel))
              }
            },
            avoidCrowdedTrailing = true,
          )
        }
        SpeechModelUi.Installing ->
          IslandRow(
            headline = headline,
            leading = AppIcons.Mic,
            supportingContent = {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
              ) {
                LoadingIndicator(Modifier.testTag(SettingsTags.SPEECH_PROGRESS))
                SpeechStateText(stringResource(R.string.settings_speech_installing))
              }
            },
          )
        is SpeechModelUi.Ready ->
          IslandRow(
            headline = headline,
            leading = AppIcons.Mic,
            supportingContent = {
              SpeechStatus(
                stringResource(R.string.settings_speech_ready),
                pluralStringResource(
                  R.plurals.settings_speech_size,
                  speech.bytes.toMegabytes(),
                  speech.bytes.toMegabytes(),
                ),
              )
            },
            trailing = {
              TextButton(
                onClick = onDelete,
                modifier =
                  Modifier.heightIn(min = AppTheme.sizes.touchTarget)
                    .testTag(SettingsTags.SPEECH_DELETE),
              ) {
                Text(stringResource(R.string.settings_speech_delete))
              }
            },
            avoidCrowdedTrailing = true,
          )
        is SpeechModelUi.Failed ->
          IslandRow(
            headline = headline,
            leading = AppIcons.Mic,
            supporting = stringResource(speech.reason.labelRes()),
            onClick = onDownload,
            trailing = {
              TextButton(
                onClick = onDelete,
                modifier =
                  Modifier.heightIn(min = AppTheme.sizes.touchTarget)
                    .testTag(SettingsTags.SPEECH_DELETE),
              ) {
                Text(stringResource(R.string.settings_speech_delete))
              }
            },
            avoidCrowdedTrailing = true,
          )
      }
    }
  }
  if (confirmDelete) {
    AlertDialog(
      onDismissRequest = onDismissDelete,
      title = { Text(stringResource(R.string.settings_speech_delete_title)) },
      text = { Text(stringResource(R.string.settings_speech_delete_body)) },
      confirmButton = {
        TextButton(
          onClick = onConfirmDelete,
          modifier =
            Modifier.heightIn(min = AppTheme.sizes.touchTarget)
              .testTag(SettingsTags.SPEECH_DELETE_CONFIRM),
        ) {
          Text(stringResource(R.string.settings_speech_delete))
        }
      },
      dismissButton = {
        TextButton(
          onClick = onDismissDelete,
          modifier = Modifier.heightIn(min = AppTheme.sizes.touchTarget),
        ) {
          Text(stringResource(R.string.settings_speech_cancel))
        }
      },
    )
  }
}

/** The state word and a separate size badge; at a large font scale the badge wraps whole. */
@Composable
private fun SpeechStatus(state: String, size: String) {
  FlowRow(
    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
    itemVerticalAlignment = Alignment.CenterVertically,
  ) {
    SpeechStateText(state)
    StatusBadge(label = size, tone = BadgeTone.Neutral)
  }
}

@Composable
private fun SpeechStateText(text: String) {
  Text(
    text,
    // A slightly tighter track keeps the localized status word whole in a narrow row.
    style = MaterialTheme.typography.bodyMedium.copy(letterSpacing = (-0.08).em),
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
}

/** Places, their available-item counts and the carried set (F2, F17). */
@Composable
private fun PlacesSection(
  state: SettingsUiState,
  onAddPlace: () -> Unit,
  onOpenPlace: (String) -> Unit,
  onOpenCarried: () -> Unit,
  modifier: Modifier = Modifier,
) {
  IslandGroup(title = stringResource(R.string.settings_places), modifier = modifier) {
    state.places.forEach { place ->
      row("place-${place.id}") {
        val available = place.inventory.values.count { it == EquipmentStatus.Available }
        IslandRow(
          headline =
            if (place.name == DefaultInventory.GYM_NAME) stringResource(R.string.settings_gym)
            else place.name,
          leading = Icons.Default.Place,
          supporting = stringResource(place.type.labelRes()),
          trailing = {
            StatusBadge(
              label =
                pluralStringResource(
                  R.plurals.settings_equipment_available,
                  available,
                  available,
                ),
              tone = BadgeTone.Primary,
            )
          },
          modifier = Modifier.testTag(SettingsTags.placeRow(place.id)),
          onClick = { onOpenPlace(place.id) },
          avoidCrowdedTrailing = true,
        )
      }
    }
    row("add-place") {
      IslandRow(
        headline = stringResource(R.string.settings_add_place),
        leading = Icons.Default.Add,
        modifier = Modifier.testTag(SettingsTags.ADD_PLACE),
        onClick = onAddPlace,
      )
    }
    row("carried") {
      IslandRow(
        headline = stringResource(R.string.settings_carried_equipment),
        leading = Icons.Default.Build,
        supporting =
          if (state.carriedCount == 0) stringResource(R.string.settings_carried_not_set) else null,
        trailing =
          if (state.carriedCount > 0) {
            {
              StatusBadge(
                label =
                  pluralStringResource(
                    R.plurals.settings_place_items,
                    state.carriedCount,
                    state.carriedCount,
                  ),
                tone = BadgeTone.Tertiary,
              )
            }
          } else null,
        modifier = Modifier.testTag(SettingsTags.CARRIED),
        onClick = onOpenCarried,
        avoidCrowdedTrailing = true,
      )
    }
  }
}

@Composable
private fun ConnectionTrailing(connection: ConnectionUi) {
  when (connection) {
    ConnectionUi.Idle -> Unit
    ConnectionUi.Checking -> LoadingIndicator(modifier = Modifier.testTag(SettingsTags.CHECKING))
    ConnectionUi.Ok ->
      ConnectionBadge(
        text = stringResource(R.string.settings_connected),
        container = MaterialTheme.colorScheme.primaryContainer,
        content = MaterialTheme.colorScheme.onPrimaryContainer,
      )
    is ConnectionUi.Failed ->
      ConnectionBadge(
        text = stringResource(connection.kind.labelRes()),
        container = MaterialTheme.colorScheme.errorContainer,
        content = MaterialTheme.colorScheme.onErrorContainer,
      )
  }
}

/** Connection status on a tonal container: text uses the container's own on-role. */
@Composable
private fun ConnectionBadge(text: String, container: Color, content: Color) {
  Surface(color = container, contentColor = content, shape = MaterialTheme.shapes.small) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelLarge,
      textAlign = TextAlign.Center,
      modifier = Modifier.padding(horizontal = AppTheme.spacing.s, vertical = AppTheme.spacing.xs),
    )
  }
}

/** The palette row cannot be opened while wallpaper colors drive the scheme. */
private const val DISABLED_ALPHA = 0.6f

/** Test tags for the parts of the screen that carry no text. */
internal object SettingsTags {
  const val BUSY = "settings-busy"
  const val CHECKING = "settings-checking"
  const val SPEECH_PROGRESS = "settings-speech-progress"
  const val SPEECH_DOWNLOAD = "settings-speech-download"
  const val SPEECH_DELETE = "settings-speech-delete"
  const val SPEECH_DELETE_CONFIRM = "settings-speech-delete-confirm"
  const val ADD_PLACE = "settings-add-place"
  const val CARRIED = "settings-carried-equipment"

  fun placeRow(id: String): String = "settings-place:$id"
}

private fun PlaceType.labelRes() =
  when (this) {
    PlaceType.Gym -> R.string.settings_place_type_gym
    PlaceType.Home -> R.string.settings_place_type_home
    PlaceType.Outdoors -> R.string.settings_place_type_outdoors
    PlaceType.OutdoorPark -> R.string.settings_place_type_outdoor_park
  }

private fun ConnectionFailureUi.labelRes(): Int =
  when (this) {
    ConnectionFailureUi.NotConfigured -> R.string.settings_error_not_configured
    ConnectionFailureUi.Offline -> R.string.settings_error_offline
    ConnectionFailureUi.Timeout -> R.string.settings_error_timeout
    ConnectionFailureUi.Unauthorized -> R.string.settings_error_unauthorized
    ConnectionFailureUi.RateLimited -> R.string.settings_error_rate_limited
    ConnectionFailureUi.Rejected -> R.string.settings_error_rejected
    ConnectionFailureUi.Server -> R.string.settings_error_server
    ConnectionFailureUi.InvalidAnswer -> R.string.settings_error_invalid_answer
  }

private fun SpeechFailureUi.labelRes(): Int =
  when (this) {
    SpeechFailureUi.Network -> R.string.settings_speech_failure_network
    SpeechFailureUi.Checksum -> R.string.settings_speech_failure_checksum
    SpeechFailureUi.Storage -> R.string.settings_speech_failure_storage
  }

private fun ThemeModeUi.labelRes(): Int =
  when (this) {
    ThemeModeUi.System -> R.string.settings_theme_system
    ThemeModeUi.Light -> R.string.settings_theme_light
    ThemeModeUi.Dark -> R.string.settings_theme_dark
  }

@Preview(name = "Speech settings, downloading, light")
@Composable
private fun SpeechSectionDownloadingPreview() =
  AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
    SpeechSection(
      SpeechModelUi.Downloading(45_000_000L, SpeechModel.GigaAmV4.totalBytes),
      {},
      {},
      {},
      {},
      {},
    )
  }

@Preview(name = "Settings content, connected, light")
@Composable
private fun SettingsContentConnectedPreview() {
  AppTheme {
    Surface {
      SettingsContent(
        state = previewSettingsUiState,
        onEditBaseUrl = {},
        onEditModel = {},
        onEditKey = {},
        onEditBudget = {},
        onCheckConnection = {},
        onEditSeed = {},
        onFrequency = {},
        onThemeMode = {},
        onPalette = {},
        onPureBlack = {},
        onDynamicColor = {},
        onExport = {},
        onImport = {},
        onSources = {},
        onMessageShown = {},
        modifier = Modifier.fillMaxSize(),
      )
    }
  }
}

/**
 * No-op callbacks for the navigation entry point and tests; the modifier stays the first option.
 */
@Composable
internal fun NoOpSettingsContent(
  state: SettingsUiState,
  modifier: Modifier = Modifier,
  onEditBaseUrl: () -> Unit = {},
  onEditModel: () -> Unit = {},
  onEditKey: () -> Unit = {},
  onEditBudget: () -> Unit = {},
  onCheckConnection: () -> Unit = {},
  onEditSeed: () -> Unit = {},
  onFrequency: (Int) -> Unit = {},
  onThemeMode: (ThemeModeUi) -> Unit = {},
  onPalette: () -> Unit = {},
  onPureBlack: (Boolean) -> Unit = {},
  onDynamicColor: (Boolean) -> Unit = {},
  onExport: () -> Unit = {},
  onImport: () -> Unit = {},
  onSources: () -> Unit = {},
  onMessageShown: () -> Unit = {},
  onSpeechDownload: () -> Unit = {},
  onSpeechCancel: () -> Unit = {},
  onSpeechDelete: () -> Unit = {},
  onSpeechDeleteConfirm: () -> Unit = {},
  onSpeechDeleteDismiss: () -> Unit = {},
  speechDeleteConfirmation: Boolean = false,
  onImportConfirm: () -> Unit = {},
  onImportDismiss: () -> Unit = {},
  onLanguage: (AppLocaleUi) -> Unit = {},
  onAddPlace: () -> Unit = {},
  onOpenPlace: (String) -> Unit = {},
  onOpenCarried: () -> Unit = {},
) {
  SettingsContent(
    state,
    onEditBaseUrl,
    onEditModel,
    onEditKey,
    onEditBudget,
    onCheckConnection,
    onEditSeed,
    onFrequency,
    onThemeMode,
    onPalette,
    onPureBlack,
    onDynamicColor,
    onExport,
    onImport,
    onSources,
    onMessageShown,
    modifier,
    onSpeechDownload,
    onSpeechCancel,
    onSpeechDelete,
    onSpeechDeleteConfirm,
    onSpeechDeleteDismiss,
    speechDeleteConfirmation,
    onImportConfirm,
    onImportDismiss,
    onLanguage,
    onAddPlace,
    onOpenPlace,
    onOpenCarried,
  )
}

/** Binds one-shot settings messages to their resources, keeping the screen body small. */
@Composable
private fun SettingsMessage.text(): String =
  when (this) {
    SettingsMessage.Exported -> stringResource(R.string.settings_message_exported)
    SettingsMessage.Imported -> stringResource(R.string.settings_message_imported)
    SettingsMessage.ImportUnsupportedVersion ->
      stringResource(R.string.settings_message_unsupported_version)
    SettingsMessage.ImportTooLarge -> stringResource(R.string.settings_message_import_too_large)
    SettingsMessage.ImportActiveWorkout ->
      stringResource(R.string.settings_message_import_active_workout)
    SettingsMessage.ImportInvalid -> stringResource(R.string.settings_message_invalid)
    SettingsMessage.ExportFailed -> stringResource(R.string.settings_message_export_failed)
    SettingsMessage.SaveFailed -> stringResource(R.string.settings_message_save_failed)
  }
