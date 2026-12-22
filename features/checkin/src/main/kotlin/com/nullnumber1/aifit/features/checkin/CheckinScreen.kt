package com.nullnumber1.aifit.features.checkin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.FREE_TEXT_MAX_LENGTH
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.history.BodyArea
import com.nullnumber1.aifit.core.ui.component.AppIcons
import com.nullnumber1.aifit.core.ui.component.ChoiceButtonGroup
import com.nullnumber1.aifit.core.ui.component.DictationButton
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.component.FadeOverflowOrientation
import com.nullnumber1.aifit.core.ui.component.SectionHeader
import com.nullnumber1.aifit.core.ui.component.ShapedIcon
import com.nullnumber1.aifit.core.ui.component.TonalBackground
import com.nullnumber1.aifit.core.ui.component.TonalBackgroundGeometry
import com.nullnumber1.aifit.core.ui.component.breakableAfterHyphens
import com.nullnumber1.aifit.core.ui.component.bringIntoViewAs
import com.nullnumber1.aifit.core.ui.component.entrance
import com.nullnumber1.aifit.core.ui.component.fadeOverflow
import com.nullnumber1.aifit.core.ui.component.fadeOverflowToBackground
import com.nullnumber1.aifit.core.ui.component.isLowWindowAboveKeyboard
import com.nullnumber1.aifit.core.ui.component.keepCursorClearOfFades
import com.nullnumber1.aifit.core.ui.component.rememberLimitedInput
import com.nullnumber1.aifit.core.ui.component.rememberTonalBackgroundPainter
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.core.ui.place.placeDisplayName
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.checkin.CheckinUiState.Companion.LONG_MINUTES
import com.nullnumber1.aifit.features.checkin.CheckinUiState.Companion.MAX_ENERGY
import com.nullnumber1.aifit.features.checkin.CheckinUiState.Companion.MIN_ENERGY
import com.nullnumber1.aifit.features.checkin.CheckinUiState.Companion.SHORT_MINUTES
import kotlin.math.ceil
import kotlin.math.floor
import kotlinx.coroutines.flow.collectLatest

/** Entry point used by navigation: shows the default state until a host supplies callbacks. */
@Composable
fun CheckinScreen(modifier: Modifier = Modifier) {
  CheckinScreen(
    state = CheckinUiState(),
    onMinutes = {},
    onEnergy = {},
    onToggleArea = {},
    onNote = {},
    onGenerate = {},
    onTogglePartner = {},
    modifier = modifier,
  )
}

/** Stateless check-in screen; the host owns [state] and reacts to the callbacks. */
@Composable
fun CheckinScreen(
  state: CheckinUiState,
  onMinutes: (Int) -> Unit,
  onEnergy: (Int?) -> Unit,
  onToggleArea: (BodyArea) -> Unit,
  onNote: (String) -> Unit,
  onGenerate: () -> Unit,
  modifier: Modifier = Modifier,
  onDictate: () -> Unit = {},
  dictationButton: DictationButtonState? = null,
  modelDownloadMb: Pair<Int, Int>? = null,
  onPlace: (String) -> Unit = {},
  onToggleCarried: (EquipmentRef) -> Unit = {},
  onTogglePartner: () -> Unit = {},
) {
  var backgroundGeometry by remember {
    mutableStateOf(TonalBackgroundGeometry(Size.Zero, Offset.Zero))
  }
  val scrollState = rememberScrollState()
  val backgroundPainter = rememberTonalBackgroundPainter()
  var viewportOrigin by remember { mutableStateOf(Offset.Zero) }
  // In a low window, also when only the keyboard makes it low, the action would cover the field
  // that is being edited, so it ends the form instead. The form itself stays in place: the field
  // keeps its focus, text and cursor when the keyboard opens and closes.
  val lowWindow = isLowWindowAboveKeyboard()
  val noteView = rememberNoteView(lowWindow)
  TonalBackground(
    modifier = modifier.fillMaxSize(),
    onGeometry = { backgroundGeometry = it },
  ) {
    Scaffold(
      modifier = Modifier.fillMaxSize(),
      containerColor = Color.Transparent,
      contentWindowInsets = WindowInsets.safeDrawing,
      bottomBar = {
        if (!lowWindow) {
          GenerateButton(
            state.canGenerate,
            onGenerate,
            Modifier.windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                  WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal,
                ),
              )
              .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.m),
          )
        }
      },
    ) { contentPadding ->
      Column(
        modifier =
          Modifier.padding(contentPadding)
            .onSizeChanged { noteView.viewportHeight = it.height }
            // The fades wrap the scroll, not its content: their bounds must be the viewport,
            // otherwise the gradients land beyond the visible edges.
            .onGloballyPositioned { viewportOrigin = it.positionInWindow() }
            .fadeOverflowToBackground(
              scrollState.canScrollBackward,
              backgroundPainter,
              backgroundGeometry.size,
              viewportOrigin - backgroundGeometry.origin,
              fromTop = true,
            )
            .fadeOverflowToBackground(
              scrollState.canScrollForward,
              backgroundPainter,
              backgroundGeometry.size,
              viewportOrigin - backgroundGeometry.origin,
            )
            .verticalScroll(scrollState)
            // In a low window the whole field is shown instead of one line.
            .keepCursorClearOfFades(scrollState) { !noteView.showsWholeField }
            .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.m)
            .fillMaxWidth()
            .testTag(CheckinTags.SCROLL),
        verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xl),
      ) {
        Text(
          text = stringResource(R.string.checkin_title),
          style = MaterialTheme.typography.displaySmall,
          modifier = Modifier.semantics { heading() },
        )
        if (state.places.isNotEmpty()) {
          CheckinSection(
            stringResource(R.string.checkin_place_label),
            Icons.Default.Place,
            Modifier.entrance(0),
          ) {
            // One place per workout: the same single-choice group as the time and energy
            // islands. Long place names wrap inside content-sized buttons on several rows.
            ChoiceButtonGroup(
              options = state.places,
              selected = state.selectedPlace,
              optionLabel = { place ->
                placeDisplayName(place.name, place.type).breakableAfterHyphens()
              },
              onSelect = { place -> onPlace(place.id) },
              allowOverflow = false,
              wrapWhenCrowded = true,
              wrappedCheckOnOwnLine = true,
              // The island is surfaceContainer; unselected segments must stay one step above it.
              unselectedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
          }
        }
        if (state.carriedVisible) {
          CheckinSection(
            stringResource(R.string.checkin_carried_label),
            AppIcons.Dumbbell,
            Modifier.entrance(1),
          ) {
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
              verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
            ) {
              state.carriedPool.forEach { item ->
                val selected = item in state.carried
                FilterChip(
                  selected = selected,
                  onClick = { onToggleCarried(item) },
                  label = { ChipLabel(equipmentLabel(item, state.customNames)) },
                  leadingIcon =
                    if (selected) {
                      { Icon(Icons.Default.Check, contentDescription = null) }
                    } else null,
                  colors = filterChipColors(),
                  border = filterChipBorder(selected),
                  modifier = Modifier.heightIn(min = AppTheme.sizes.touchTarget),
                )
              }
            }
          }
        }
        CheckinSection(
          stringResource(R.string.checkin_time_label),
          AppIcons.Stopwatch,
          Modifier.entrance(2),
        ) {
          ChoiceButtonGroup(
            options = listOf(SHORT_MINUTES, LONG_MINUTES),
            selected = state.minutes,
            optionLabel = { pluralStringResource(R.plurals.checkin_minutes_option, it, it) },
            onSelect = onMinutes,
            // The island is surfaceContainer; unselected segments must stay one step above it.
            unselectedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
          )
        }
        CheckinSection(
          stringResource(R.string.checkin_energy_label),
          AppIcons.Bolt,
          Modifier.entrance(3),
        ) {
          val energyLevels = MIN_ENERGY..MAX_ENERGY
          ChoiceButtonGroup(
            options = energyLevels.toList(),
            selected = state.energy,
            optionLabel = { stringResource(R.string.checkin_energy_option, it) },
            optionDescription = {
              stringResource(R.string.checkin_energy_option_description, it, MAX_ENERGY)
            },
            onSelect = onEnergy,
            onDeselect = { onEnergy(null) },
            unselectedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
          )
        }
        CheckinSection(
          stringResource(R.string.checkin_partner_section),
          Icons.Default.Person,
          Modifier.entrance(4),
        ) {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
          ) {
            val selected = state.withPartner
            FilterChip(
              selected = selected,
              onClick = onTogglePartner,
              label = { Text(stringResource(R.string.checkin_partner_label)) },
              leadingIcon =
                if (selected) {
                  { Icon(Icons.Default.Check, contentDescription = null) }
                } else null,
              colors = filterChipColors(),
              border = filterChipBorder(selected),
              modifier = Modifier.heightIn(min = AppTheme.sizes.touchTarget),
            )
          }
        }
        CheckinSection(
          stringResource(R.string.checkin_sore_label),
          Icons.Default.Warning,
          Modifier.entrance(5),
        ) {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
          ) {
            BodyArea.entries.forEach { area ->
              val selected = area in state.soreAreas
              FilterChip(
                selected = selected,
                onClick = { onToggleArea(area) },
                label = { Text(bodyAreaLabel(area)) },
                leadingIcon =
                  if (selected) {
                    { Icon(Icons.Default.Check, contentDescription = null) }
                  } else null,
                colors = filterChipColors(),
                border = filterChipBorder(selected),
                modifier = Modifier.heightIn(min = AppTheme.sizes.touchTarget),
              )
            }
          }
        }
        CheckinSection(
          stringResource(R.string.checkin_note_section),
          Icons.Default.Edit,
          Modifier.entrance(6),
        ) {
          val input = rememberLimitedInput(state.note, FREE_TEXT_MAX_LENGTH, onNote)
          OutlinedTextField(
            value = input.value,
            onValueChange = input.onValueChange,
            visualTransformation = input.followCursor,
            label = { Text(stringResource(R.string.checkin_note_label)) },
            trailingIcon =
              if (dictationButton == null) {
                null
              } else {
                { DictationButton(state = dictationButton, onClick = onDictate) }
              },
            supportingText = {
              Column {
                Text(
                  text =
                    pluralStringResource(
                      R.plurals.checkin_note_length,
                      state.note.length,
                      state.note.length,
                      FREE_TEXT_MAX_LENGTH,
                    ),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                modelDownloadMb?.let { (downloaded, total) ->
                  Text(
                    text =
                      stringResource(
                        R.string.checkin_model_download_progress,
                        downloaded,
                        total,
                      ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                }
              }
            },
            modifier =
              Modifier.fillMaxWidth()
                .then(input.plainSemantics)
                .onSizeChanged { noteView.fieldSize = it }
                .bringIntoViewRequester(noteView.requester)
                .bringIntoViewAs(noteView::areaToShow)
                .onFocusChanged { noteView.focused = it.hasFocus },
            minLines = if (lowWindow) 1 else NOTE_LINES,
            // A long note scrolls inside the field, so the whole field fits above the keyboard.
            maxLines = if (lowWindow) LOW_WINDOW_NOTE_LINES else Int.MAX_VALUE,
          )
        }
        if (lowWindow) GenerateButton(state.canGenerate, onGenerate)
      }
    }
  }
}

private const val NOTE_LINES = 3
private const val LOW_WINDOW_NOTE_LINES = 2

/** What decides whether the note field can be shown whole. */
@Stable
private class NoteView {
  val requester = BringIntoViewRequester()
  var focused by mutableStateOf(false)
  var fieldSize by mutableStateOf(IntSize.Zero)
  var viewportHeight by mutableIntStateOf(0)

  var lowWindow by mutableStateOf(false)
  var fade by mutableFloatStateOf(0f)

  /** A low window shows the whole field, if it fits, and not only the line with the cursor. */
  val showsWholeField: Boolean
    get() = lowWindow && fieldSize.height in 1..viewportHeight

  fun areaToShow(line: Rect): Rect = if (showsWholeField) wholeField() else line

  /** The field with as much of [fade] above and below it as the viewport has room for. */
  fun wholeField(): Rect {
    val margin = minOf(fade, (viewportHeight - fieldSize.height) / 2f)
    return Rect(0f, -margin, fieldSize.width.toFloat(), fieldSize.height + margin)
  }
}

/**
 * A focused field scrolls only its cursor into view. In a low window the whole field is brought
 * there again after every change of the space above the keyboard, clear of the scroll-edge fades.
 */
@Composable
private fun rememberNoteView(lowWindow: Boolean): NoteView {
  val note = remember { NoteView() }
  val fade = with(LocalDensity.current) { AppTheme.spacing.xl.toPx() }
  SideEffect {
    note.lowWindow = lowWindow
    note.fade = fade
  }
  LaunchedEffect(note, lowWindow, fade) {
    if (!lowWindow) return@LaunchedEffect
    snapshotFlow { Triple(note.focused, note.fieldSize, note.viewportHeight) }
      .collectLatest { (focused) ->
        if (focused && note.showsWholeField) note.requester.bringIntoView(note.wholeField())
      }
  }
  return note
}

/** No second surface under the action: the pill floats on the tonal screen background. */
@Composable
private fun GenerateButton(
  enabled: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Button(
    onClick = onClick,
    enabled = enabled,
    shape = MaterialTheme.shapes.extraLarge,
    modifier =
      Modifier.fillMaxWidth()
        .then(modifier)
        .heightIn(min = AppTheme.sizes.primaryAction)
        .testTag(CheckinTags.PINNED),
  ) {
    GenerateLabel()
  }
}

/**
 * The icon and the label of the primary action as one centered group. A wrapped text is measured at
 * the full width it was offered, which would leave the icon at the far edge of the pill, so the
 * label takes the width of its longest line instead.
 */
@Composable
private fun GenerateLabel() {
  val density = LocalDensity.current
  val iconSize = AppTheme.spacing.xl
  var firstLineCenter by remember { mutableStateOf(0.dp) }
  Row(verticalAlignment = Alignment.Top) {
    Icon(
      Icons.Default.PlayArrow,
      contentDescription = null,
      modifier =
        Modifier.size(iconSize)
          .offset {
            val offset = (firstLineCenter - iconSize / 2).coerceAtLeast(0.dp)
            IntOffset(0, offset.roundToPx())
          }
          .testTag(CheckinTags.GENERATE_ICON),
    )
    Spacer(Modifier.width(AppTheme.spacing.s))
    // Written by the text while it is measured and read right after, in the same measure pass.
    val lines = remember { LabelLines() }
    Text(
      text = stringResource(R.string.checkin_generate),
      style = MaterialTheme.typography.titleMedium,
      textAlign = TextAlign.Center,
      onTextLayout = { layout ->
        lines.layout = layout
        firstLineCenter =
          with(density) { ((layout.getLineTop(0) + layout.getLineBottom(0)) / 2f).toDp() }
      },
      modifier =
        Modifier.layout { measurable, constraints ->
          val placeable = measurable.measure(constraints)
          val start = lines.start()
          layout(lines.end(placeable.width) - start, placeable.height) {
            placeable.place(-start, 0)
          }
        },
    )
  }
}

/** Horizontal extent of the widest line of a centered label, in whole pixels. */
private class LabelLines {
  var layout: TextLayoutResult? = null

  fun start(): Int =
    layout?.let { text -> floor((0 until text.lineCount).minOf(text::getLineLeft)).toInt() } ?: 0

  fun end(width: Int): Int =
    layout?.let { text -> ceil((0 until text.lineCount).maxOf(text::getLineRight)).toInt() }
      ?: width
}

/** One check-in input: an island with an anchor icon and a section header above its control. */
@Composable
private fun CheckinSection(
  title: String,
  icon: ImageVector,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainer,
    contentColor = MaterialTheme.colorScheme.onSurface,
    shape = MaterialTheme.shapes.large,
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(AppTheme.spacing.l),
      verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        ShapedIcon(icon)
        SectionHeader(title)
      }
      content()
    }
  }
}

/**
 * Multiple choice: selected chips get the primary fill, an onPrimary check and a visible frame.
 * Unselected labels use `onSurface`, not the Material 3 default `onSurfaceVariant` of `labelLarge`
 * (DESIGN.md, "Color and contrast").
 */
@Composable
private fun filterChipColors() =
  FilterChipDefaults.filterChipColors(
    labelColor = MaterialTheme.colorScheme.onSurface,
    selectedContainerColor = MaterialTheme.colorScheme.primary,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
    selectedTrailingIconColor = MaterialTheme.colorScheme.onPrimary,
  )

@Composable
private fun filterChipBorder(selected: Boolean) =
  FilterChipDefaults.filterChipBorder(
    enabled = true,
    selected = selected,
    borderColor = MaterialTheme.colorScheme.outlineVariant,
    selectedBorderColor = MaterialTheme.colorScheme.primary,
    borderWidth = AppTheme.spacing.xxs,
    selectedBorderWidth = AppTheme.spacing.xxs,
  )

/**
 * A chip label with user-provided data. A name longer than the chip fades at its edge instead of
 * breaking inside a word; the full value stays in Settings and in the chip's accessibility text.
 */
@Composable
private fun ChipLabel(text: String) {
  var overflowing by remember { mutableStateOf(false) }
  Text(
    text = text,
    maxLines = 1,
    softWrap = false,
    overflow = TextOverflow.Clip,
    onTextLayout = { overflowing = it.hasVisualOverflow },
    modifier =
      if (overflowing) Modifier.fadeOverflow(true, FadeOverflowOrientation.End) else Modifier,
  )
}

@Composable
private fun equipmentLabel(item: EquipmentRef, customNames: Map<String, String>): String =
  when (item) {
    is EquipmentRef.BuiltIn -> stringResource(item.equipment.labelRes())
    is EquipmentRef.Custom -> customNames[item.id] ?: item.id
  }

@Composable
private fun bodyAreaLabel(area: BodyArea): String =
  when (area) {
    BodyArea.Shoulders -> stringResource(R.string.checkin_area_shoulders)
    BodyArea.Elbows -> stringResource(R.string.checkin_area_elbows)
    BodyArea.Wrists -> stringResource(R.string.checkin_area_wrists)
    BodyArea.UpperBack -> stringResource(R.string.checkin_area_upper_back)
    BodyArea.LowerBack -> stringResource(R.string.checkin_area_lower_back)
    BodyArea.Hips -> stringResource(R.string.checkin_area_hips)
    BodyArea.Knees -> stringResource(R.string.checkin_area_knees)
    BodyArea.Ankles -> stringResource(R.string.checkin_area_ankles)
    BodyArea.Neck -> stringResource(R.string.checkin_area_neck)
  }

@Preview
@Composable
private fun CheckinScreenPreview() {
  AppTheme { CheckinScreen() }
}

@Preview
@Composable
private fun FilledCheckinScreenPreview() {
  AppTheme {
    CheckinScreen(
      state =
        CheckinUiState(
          minutes = LONG_MINUTES,
          energy = 4,
          soreAreas = setOf(BodyArea.LowerBack, BodyArea.Neck),
          note = "Rack is busy",
        ),
      onMinutes = {},
      onEnergy = {},
      onToggleArea = {},
      onNote = {},
      onGenerate = {},
    )
  }
}

/** A non-gym place reveals the carried items the owner may bring. */
@Preview
@Composable
private fun PlacesCheckinScreenPreview() {
  val kettlebell = EquipmentRef.BuiltIn(Equipment.Kettlebell)
  AppTheme {
    CheckinScreen(
      state =
        CheckinUiState(
          minutes = LONG_MINUTES,
          places =
            listOf(
              Place("gym", "Gym", PlaceType.Gym),
              Place("home", "Home", PlaceType.Home),
            ),
          selectedPlaceId = "home",
          carriedPool = setOf(kettlebell, EquipmentRef.BuiltIn(Equipment.Band)),
          carried = setOf(kettlebell),
        ),
      onMinutes = {},
      onEnergy = {},
      onToggleArea = {},
      onNote = {},
      onGenerate = {},
    )
  }
}

/** Dictation is optional: the microphone appears only when a host supplies its state. */
@Preview
@Composable
private fun DictationCheckinScreenPreview() {
  AppTheme {
    CheckinScreen(
      state = CheckinUiState(note = "Rack is busy"),
      onMinutes = {},
      onEnergy = {},
      onToggleArea = {},
      onNote = {},
      onGenerate = {},
      onDictate = {},
      dictationButton = DictationButtonState.Idle,
    )
  }
}
