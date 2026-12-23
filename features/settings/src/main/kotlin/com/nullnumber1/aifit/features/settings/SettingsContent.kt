package com.nullnumber1.aifit.features.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.speech.SpeechModel
import com.nullnumber1.aifit.core.ui.R as CoreUiR
import com.nullnumber1.aifit.core.ui.component.AppIcons
import com.nullnumber1.aifit.core.ui.component.BadgeTone
import com.nullnumber1.aifit.core.ui.component.FadeOverflowOrientation
import com.nullnumber1.aifit.core.ui.component.FrequencyPicker
import com.nullnumber1.aifit.core.ui.component.SectionHeader
import com.nullnumber1.aifit.core.ui.component.ShapedIcon
import com.nullnumber1.aifit.core.ui.component.SpeechDownloadFailure
import com.nullnumber1.aifit.core.ui.component.SpeechDownloadStatus
import com.nullnumber1.aifit.core.ui.component.SpeechModelDownloadStatus
import com.nullnumber1.aifit.core.ui.component.StatusBadge
import com.nullnumber1.aifit.core.ui.component.TonalBackground
import com.nullnumber1.aifit.core.ui.component.TonalBackgroundGeometry
import com.nullnumber1.aifit.core.ui.component.entrance
import com.nullnumber1.aifit.core.ui.component.fadeOverflow
import com.nullnumber1.aifit.core.ui.component.fadeOverflowToBackground
import com.nullnumber1.aifit.core.ui.component.island.IslandChoiceRow
import com.nullnumber1.aifit.core.ui.component.island.IslandGroup
import com.nullnumber1.aifit.core.ui.component.island.IslandGroupScope
import com.nullnumber1.aifit.core.ui.component.island.IslandRow
import com.nullnumber1.aifit.core.ui.component.island.SwitchRow
import com.nullnumber1.aifit.core.ui.component.island.islandRowAnchor
import com.nullnumber1.aifit.core.ui.component.messageRes
import com.nullnumber1.aifit.core.ui.component.rememberTonalBackgroundPainter
import com.nullnumber1.aifit.core.ui.motion.SettledFlexibleTopAppBar
import com.nullnumber1.aifit.core.ui.motion.rememberTwoRowsTopBar
import com.nullnumber1.aifit.core.ui.place.placeDisplayName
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
  val scrollState = rememberScrollState()
  val (scrollBehavior, topBarSettle) = rememberTwoRowsTopBar(showsContent = true, scrollState)
  var backgroundGeometry by remember {
    mutableStateOf(TonalBackgroundGeometry(Size.Zero, Offset.Zero))
  }
  val backgroundPainter = rememberTonalBackgroundPainter()
  var viewportOrigin by remember { mutableStateOf(Offset.Zero) }
  TonalBackground(
    modifier = modifier.fillMaxSize(),
    onGeometry = { backgroundGeometry = it },
  ) {
    Scaffold(
      modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
      containerColor = Color.Transparent,
      topBar = {
        Column {
          SettledFlexibleTopAppBar(
            title = { Text(text = stringResource(R.string.settings_title)) },
            subtitle = { Text(text = stringResource(R.string.settings_subtitle)) },
            colors =
              TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                // The fade below the bar ends in the pixels behind it, so the scrolled bar has no
                // tint.
                scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
              ),
            settle = topBarSettle,
            scrollBehavior = scrollBehavior,
            modifier = Modifier.testTag(SettingsTags.TOP_BAR),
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
          // The padding is outside the scroll: the viewport and its fade start below the header.
          Modifier.padding(contentPadding)
            .testTag(SettingsTags.SCROLL)
            .onGloballyPositioned { viewportOrigin = it.positionInWindow() }
            .fadeOverflowToBackground(
              false,
              backgroundPainter,
              backgroundGeometry.size,
              viewportOrigin - backgroundGeometry.origin,
              fromTop = true,
            )
            .verticalScroll(scrollState)
            .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.m)
            .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xl),
      ) {
        SettingsSection(
          title = stringResource(R.string.settings_coach),
          modifier = Modifier.entrance(0),
        ) {
          // The endpoint is information that must stay readable: it wraps only after a slash and a
          // segment too wide for the row is clipped with a fade. The edit sheet shows the full
          // value. The model id is one line with the same fade.
          row("base-url") {
            val endpoint = state.baseUrl.ifEmpty { stringResource(R.string.settings_not_set) }
            IslandRow(
              headline = stringResource(R.string.settings_base_url),
              leadingContent = {
                SettingsRowAnchor(Icons.Default.Place)
              },
              supporting = endpoint.takeIf { state.baseUrl.isEmpty() },
              supportingContent =
                if (state.baseUrl.isEmpty()) null
                else {
                  { EndpointValue(endpoint) }
                },
              onClick = onEditBaseUrl,
            )
          }
          row("model") {
            IslandRow(
              headline = stringResource(R.string.settings_model),
              leadingContent = {
                SettingsRowAnchor(Icons.Default.Face)
              },
              supporting = state.model.ifEmpty { stringResource(R.string.settings_not_set) },
              supportingMaxLines = 1,
              onClick = onEditModel,
            )
          }
          row("key") {
            IslandRow(
              headline = stringResource(R.string.settings_api_key),
              leadingContent = {
                SettingsRowAnchor(Icons.Default.Lock)
              },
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
              leadingContent = {
                SettingsRowAnchor(Icons.Default.Info)
              },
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
              leadingContent = {
                SettingsRowAnchor(Icons.Default.Refresh)
              },
              trailing = { ConnectionTrailing(state.connection) },
              onClick = onCheckConnection,
              avoidCrowdedTrailing = true,
            )
          }
        }
        SettingsSection(
          title = stringResource(R.string.settings_about_you),
          modifier = Modifier.entrance(1),
        ) {
          row("seed") {
            IslandRow(
              headline = stringResource(R.string.settings_seed),
              leadingContent = {
                SettingsRowAnchor(Icons.Default.Person)
              },
              supporting =
                state.seedPreview.trim().ifEmpty { stringResource(R.string.settings_not_set) },
              onClick = onEditSeed,
              supportingMaxLines = 1,
            )
          }
          row("frequency") {
            IslandRow(
              headline = stringResource(R.string.settings_frequency),
              leadingContent = {
                SettingsRowAnchor(Icons.Default.DateRange)
              },
              supportingContent = {
                FrequencyPicker(
                  value = state.frequency,
                  // The control reports null while its custom field is empty or out of range;
                  // nothing is stored in that state.
                  onValueChange = { value -> if (value != null) onFrequency(value) },
                  optionLabel = {
                    pluralStringResource(R.plurals.settings_frequency_option, it, it)
                  },
                )
              },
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
        SettingsSection(
          title = stringResource(R.string.settings_appearance),
          modifier = Modifier.entrance(3),
        ) {
          row("theme") {
            IslandChoiceRow(
              leading = AppIcons.Palette,
              headline = stringResource(R.string.settings_theme),
              options = ThemeModeUi.entries,
              selected = state.themeMode,
              optionLabel = { stringResource(it.labelRes()) },
              onSelect = onThemeMode,
            )
          }
          row("language") {
            LanguageRow(state.appLocale, onLanguage)
          }
          row("palette") {
            IslandRow(
              headline = stringResource(R.string.settings_color_palette),
              supporting =
                if (state.dynamicColor) {
                  stringResource(R.string.settings_palette_dynamic_support)
                } else {
                  stringResource(state.palette.labelRes())
                },
              leadingContent = {
                PaletteSwatch(state.palette, modifier = Modifier.islandRowAnchor())
              },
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
              leading = AppIcons.Contrast,
            )
          }
          row("dynamic-color") {
            SwitchRow(
              headline = stringResource(R.string.settings_dynamic_color),
              checked = state.dynamicColor,
              onCheckedChange = onDynamicColor,
              leading = AppIcons.Colorize,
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
        SettingsSection(
          title = stringResource(R.string.settings_data),
          modifier = Modifier.entrance(5),
        ) {
          row("export") {
            IslandRow(
              headline = stringResource(R.string.settings_export),
              leadingContent = {
                SettingsRowAnchor(AppIcons.Logout)
              },
              onClick = onExport,
            )
          }
          row("import") {
            IslandRow(
              headline = stringResource(R.string.settings_import),
              leadingContent = {
                SettingsRowAnchor(AppIcons.Login)
              },
              supporting = stringResource(R.string.settings_import_support),
              onClick = onImport,
            )
          }
          row("sources") {
            IslandRow(
              headline = stringResource(R.string.settings_sources),
              leadingContent = {
                SettingsRowAnchor(Icons.Default.Info)
              },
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
 * A settings section: the shared section header on the screen's content edge above a segmented
 * island. Keeping the header outside the island gives it the same start x as the rows below it.
 */
@Composable
private fun SettingsSection(
  title: String,
  modifier: Modifier = Modifier,
  content: IslandGroupScope.() -> Unit,
) {
  Column(
    modifier = modifier,
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
  ) {
    SectionHeader(title = title)
    IslandGroup(title = null, content = content)
  }
}

/**
 * The shared anchor of a settings row: one shaped glyph with the island's anchor semantics. Module
 * visible so the Language row in this package uses the same setup as the rows above it.
 */
@Composable
internal fun SettingsRowAnchor(icon: ImageVector, modifier: Modifier = Modifier) {
  ShapedIcon(icon, modifier = modifier.islandRowAnchor())
}

/**
 * An endpoint that wraps only after a slash: segments sit next to each other with no gap, so a line
 * reads as the original text, and a segment wider than the row fades at its edge. Accessibility
 * reads the whole value at once: the visual segments are merged into one text node.
 */
@Composable
private fun EndpointValue(value: String) {
  FlowRow(Modifier.clearAndSetSemantics { text = AnnotatedString(value) }) {
    splitEndpoint(value).forEach { segment ->
      var overflowing by remember { mutableStateOf(false) }
      Text(
        text = segment,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        onTextLayout = { overflowing = it.hasVisualOverflow },
        modifier =
          Modifier.testTag(SettingsTags.BASE_URL_SEGMENT)
            .fadeOverflow(overflowing, FadeOverflowOrientation.End),
      )
    }
  }
}

/** Keeps each slash on the segment it ends, so every segment starts at a legal URL break point. */
private fun splitEndpoint(value: String): List<String> {
  val segments = mutableListOf<String>()
  var start = 0
  value.forEachIndexed { index, char ->
    if (char == '/') {
      segments += value.substring(start, index + 1)
      start = index + 1
    }
  }
  if (start < value.length) segments += value.substring(start)
  return segments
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
  SettingsSection(title = stringResource(R.string.settings_speech), modifier = modifier) {
    row("speech") {
      when (speech) {
        is SpeechModelUi.NotInstalled ->
          IslandRow(
            headline = headline,
            leadingContent = {
              SettingsRowAnchor(AppIcons.Mic)
            },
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
              RowTextAction(
                text = stringResource(CoreUiR.string.speech_model_download),
                onClick = onDownload,
                modifier = Modifier.testTag(SettingsTags.SPEECH_DOWNLOAD),
              )
            },
            avoidCrowdedTrailing = true,
          )
        SpeechModelUi.WaitingForConnection ->
          IslandRow(
            headline = headline,
            leadingContent = {
              SettingsRowAnchor(AppIcons.Mic)
            },
            supportingContent = {
              SpeechModelDownloadStatus(SpeechDownloadStatus.WaitingForConnection)
            },
            trailing = {
              RowTextAction(
                text = stringResource(R.string.settings_speech_cancel),
                onClick = onCancel,
              )
            },
            avoidCrowdedTrailing = true,
          )
        is SpeechModelUi.Downloading ->
          IslandRow(
            headline = headline,
            leadingContent = {
              SettingsRowAnchor(AppIcons.Mic)
            },
            supportingContent = {
              SpeechModelDownloadStatus(
                status =
                  SpeechDownloadStatus.Downloading(speech.downloadedBytes, speech.totalBytes),
                progressTag = SettingsTags.SPEECH_PROGRESS,
              )
            },
            trailing = {
              RowTextAction(
                text = stringResource(R.string.settings_speech_cancel),
                onClick = onCancel,
              )
            },
            avoidCrowdedTrailing = true,
          )
        SpeechModelUi.Installing ->
          IslandRow(
            headline = headline,
            leadingContent = {
              SettingsRowAnchor(AppIcons.Mic)
            },
            supportingContent = {
              SpeechModelDownloadStatus(
                status = SpeechDownloadStatus.Installing,
                progressTag = SettingsTags.SPEECH_PROGRESS,
              )
            },
          )
        is SpeechModelUi.Ready ->
          IslandRow(
            headline = headline,
            headlineModifier = Modifier.testTag(SettingsTags.SPEECH_ROW_TEXT),
            leadingContent = {
              SettingsRowAnchor(AppIcons.Mic)
            },
            // The state word is the measured supporting line: when it would break, the trailing
            // action moves below and the whole row width becomes available for the word.
            supporting = stringResource(R.string.settings_speech_ready),
            supportingContent = {
              StatusBadge(
                label =
                  pluralStringResource(
                    R.plurals.settings_speech_size,
                    speech.bytes.toMegabytes(),
                    speech.bytes.toMegabytes(),
                  ),
                tone = BadgeTone.Neutral,
              )
            },
            trailing = {
              RowTextAction(
                text = stringResource(R.string.settings_speech_delete),
                onClick = onDelete,
                modifier = Modifier.testTag(SettingsTags.SPEECH_DELETE),
                labelModifier = Modifier.testTag(SettingsTags.SPEECH_DELETE_LABEL),
              )
            },
            avoidCrowdedTrailing = true,
          )
        is SpeechModelUi.Failed ->
          IslandRow(
            headline = headline,
            headlineModifier = Modifier.testTag(SettingsTags.SPEECH_ROW_TEXT),
            leadingContent = {
              SettingsRowAnchor(AppIcons.Mic)
            },
            supporting = failureSupporting(speech.reason, speech.bytesToFree),
            onClick = onDownload,
            trailing = {
              RowTextAction(
                text = stringResource(R.string.settings_speech_delete),
                onClick = onDelete,
                modifier = Modifier.testTag(SettingsTags.SPEECH_DELETE),
                labelModifier = Modifier.testTag(SettingsTags.SPEECH_DELETE_LABEL),
              )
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

/**
 * A trailing text action whose label stays flush with the row text when a crowded row moves it
 * below the supporting copy. The reduced padding and the matching negative offset cancel out for
 * the label, while the button keeps its ripple and its full touch target.
 */
@Composable
private fun RowTextAction(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  labelModifier: Modifier = Modifier,
) {
  TextButton(
    onClick = onClick,
    modifier = modifier.offset(x = -AppTheme.spacing.xs).heightIn(min = AppTheme.sizes.touchTarget),
    contentPadding = PaddingValues(horizontal = AppTheme.spacing.xs, vertical = AppTheme.spacing.s),
  ) {
    Text(text, modifier = labelModifier)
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
    Text(
      state,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    StatusBadge(label = size, tone = BadgeTone.Neutral)
  }
}

/**
 * A pre-download space failure tells the athlete how much to free; the size uses the row's MB unit.
 */
@Composable
private fun failureSupporting(reason: SpeechFailureUi, bytesToFree: Long?): String {
  val base = stringResource(reason.toDownloadFailure().messageRes())
  if (reason != SpeechFailureUi.Storage || bytesToFree == null) return base
  val megabytes = bytesToFree.toMegabytesCeiling()
  return stringResource(
    R.string.settings_speech_failure_storage_free,
    pluralStringResource(R.plurals.settings_speech_size, megabytes, megabytes),
  )
}

private fun SpeechFailureUi.toDownloadFailure(): SpeechDownloadFailure =
  when (this) {
    SpeechFailureUi.Network -> SpeechDownloadFailure.Network
    SpeechFailureUi.Checksum -> SpeechDownloadFailure.Checksum
    SpeechFailureUi.Storage -> SpeechDownloadFailure.Storage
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
  SettingsSection(title = stringResource(R.string.settings_places), modifier = modifier) {
    state.places.forEach { place ->
      row("place-${place.id}") {
        val available = place.inventory.values.count { it == EquipmentStatus.Available }
        val name = placeDisplayName(place.name, place.type)
        val typeLabel = stringResource(place.type.labelRes())
        val locale = LocalConfiguration.current.locales[0]
        // A name equal to the type label would print the same text twice.
        val supporting =
          if (name.trim().lowercase(locale) == typeLabel.trim().lowercase(locale)) null
          else typeLabel
        IslandRow(
          headline = name,
          leadingContent = {
            SettingsRowAnchor(Icons.Default.Place)
          },
          supporting = supporting,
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
        leadingContent = {
          SettingsRowAnchor(Icons.Default.Add)
        },
        modifier = Modifier.testTag(SettingsTags.ADD_PLACE),
        onClick = onAddPlace,
      )
    }
    row("carried") {
      IslandRow(
        headline = stringResource(R.string.settings_carried_equipment),
        leadingContent = {
          SettingsRowAnchor(Icons.Default.Build)
        },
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
  const val TOP_BAR = "settings-top-bar"
  const val SCROLL = "settings-scroll"
  const val BUSY = "settings-busy"
  const val BASE_URL_SEGMENT = "settings-base-url-segment"
  const val CHECKING = "settings-checking"
  const val SPEECH_PROGRESS = "settings-speech-progress"
  const val SPEECH_DOWNLOAD = "settings-speech-download"
  const val SPEECH_DELETE = "settings-speech-delete"
  const val SPEECH_DELETE_LABEL = "settings-speech-delete-label"
  const val SPEECH_ROW_TEXT = "settings-speech-row-text"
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

private fun ThemeModeUi.labelRes(): Int =
  when (this) {
    ThemeModeUi.System -> R.string.settings_theme_system
    ThemeModeUi.Light -> R.string.settings_theme_light
    ThemeModeUi.Dark -> R.string.settings_theme_dark
  }

@Preview(name = "Speech settings, waiting for a connection")
@Composable
private fun SpeechSectionWaitingPreview() = AppTheme {
  SpeechSection(SpeechModelUi.WaitingForConnection, {}, {}, {}, {}, {})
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
