package com.nullnumber1.aifit.core.ui.place

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.data.inventory.DefaultInventory
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.FREE_TEXT_MAX_LENGTH
import com.nullnumber1.aifit.core.model.INVENTORY_NOTE_MAX_LENGTH
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.inPoolOrder
import com.nullnumber1.aifit.core.model.suggestionsFor
import com.nullnumber1.aifit.core.ui.R
import com.nullnumber1.aifit.core.ui.component.AppIcons
import com.nullnumber1.aifit.core.ui.component.BadgeTone
import com.nullnumber1.aifit.core.ui.component.ButtonIconLabel
import com.nullnumber1.aifit.core.ui.component.ChoiceButtonGroup
import com.nullnumber1.aifit.core.ui.component.ShapedIcon
import com.nullnumber1.aifit.core.ui.component.StatusBadge
import com.nullnumber1.aifit.core.ui.component.island.IslandGroup
import com.nullnumber1.aifit.core.ui.component.island.IslandRow
import com.nullnumber1.aifit.core.ui.component.island.SwitchRow
import com.nullnumber1.aifit.core.ui.component.island.islandRowAnchor
import com.nullnumber1.aifit.core.ui.component.rememberLimitedInput
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/** The counter appears only when this many characters or fewer are left. */
private const val NOTE_COUNTER_THRESHOLD = 50

/**
 * Shared body of the place editor used by settings and onboarding (F1, F2, F17). The host owns
 * [draft] and maps the callbacks to its own event type, so the two screens cannot drift in layout
 * or in the defaults applied to a place. A host that scrolls adds `keepCursorClearOfFades` after
 * its `verticalScroll` and passes [viewportHeight], so the note stays above the keyboard (#701).
 */
@Composable
fun ColumnScope.PlaceEditorBody(
  draft: PlaceDraft,
  pool: List<EquipmentItemUi>,
  onName: (String) -> Unit,
  onNameDone: () -> Unit,
  onType: (PlaceType) -> Unit,
  onWeather: (Boolean) -> Unit,
  onAddEquipment: () -> Unit,
  onRemoveItem: (EquipmentRef) -> Unit,
  onItemStatus: (EquipmentRef, EquipmentStatus) -> Unit,
  onInventoryNote: (String) -> Unit,
  onInventoryNoteDone: () -> Unit,
  onDelete: () -> Unit,
  onSave: () -> Unit,
  modifier: Modifier = Modifier,
  showDelete: Boolean = true,
  canDelete: Boolean = true,
  showSave: Boolean = true,
  locationRow: (@Composable () -> Unit)? = null,
  /** The height of the host's scroll container; decides how much of the note is kept in view. */
  viewportHeight: () -> Int = { Int.MAX_VALUE },
) {
  // Only a real focus loss commits the name, not the unfocused state of the first composition.
  var nameFocused by remember { mutableStateOf(false) }
  val name = rememberLimitedInput(draft.name, FREE_TEXT_MAX_LENGTH, onName)
  OutlinedTextField(
    value = name.value,
    onValueChange = name.onValueChange,
    label = { Text(stringResource(R.string.place_editor_name)) },
    isError = draft.nameError,
    supportingText =
      if (draft.nameError) {
        { Text(stringResource(R.string.place_editor_name_required)) }
      } else null,
    singleLine = true,
    modifier =
      Modifier.fillMaxWidth().then(modifier).testTag(PlaceEditorTags.NAME).onFocusChanged {
        if (nameFocused && !it.isFocused) onNameDone()
        nameFocused = it.isFocused
      },
  )
  ChoiceButtonGroup(
    options = PlaceType.entries,
    selected = draft.type,
    optionLabel = { stringResource(it.labelRes()) },
    optionDescription = { stringResource(it.labelRes()) },
    onSelect = onType,
  )
  // Shared with Settings: the switch is a plain row, not an island row.
  SwitchRow(
    headline = stringResource(R.string.place_editor_weather),
    checked = draft.weatherMatters,
    onCheckedChange = onWeather,
  )
  // The host supplies its own island for the location row; do not wrap it twice.
  if (locationRow != null) {
    locationRow()
  }
  IslandGroup(title = stringResource(R.string.place_editor_inventory)) {
    // One order for a new and a saved place: catalog order, then custom creation order.
    val orderedRefs =
      draft.inventory.keys.inPoolOrder(
        DefaultInventory.displayOrder(pool.map(EquipmentItemUi::ref)),
      )
    orderedRefs.forEach { ref ->
      val status = draft.inventory.getValue(ref)
      row(ref.asText()) {
        val label = ref.labelFor(pool)
        IslandRow(
          headline = label,
          leadingContent = {
            ShapedIcon(AppIcons.Dumbbell, modifier = Modifier.islandRowAnchor())
          },
          supportingContent = {
            StatusBadge(label = stringResource(status.labelRes()), tone = status.badgeTone())
          },
          modifier = Modifier.testTag(PlaceEditorTags.inventoryItem(ref)),
          trailing = {
            IconButton(onClick = { onRemoveItem(ref) }) {
              Icon(
                Icons.Default.Close,
                contentDescription = stringResource(R.string.place_editor_remove_item, label),
              )
            }
          },
          onClick = {
            onItemStatus(
              ref,
              if (status == EquipmentStatus.Available) EquipmentStatus.Unverified
              else EquipmentStatus.Available,
            )
          },
          avoidCrowdedTrailing = true,
        )
      }
    }
    // Adding equipment is a secondary action of the inventory island, not a second primary
    // button next to Save.
    row("add-equipment") {
      IslandRow(
        headline = stringResource(R.string.place_editor_add_equipment),
        leadingContent = { ShapedIcon(Icons.Default.Add, modifier = Modifier.islandRowAnchor()) },
        modifier = Modifier.testTag(PlaceEditorTags.ADD_EQUIPMENT),
        onClick = onAddEquipment,
      )
    }
  }
  InventoryNoteField(draft.inventoryNote, onInventoryNote, onInventoryNoteDone, viewportHeight)
  if (showDelete) {
    val deleteReason = stringResource(R.string.place_editor_delete_last)
    // The reason belongs to the control it explains: directly under the button, centered with
    // it, and part of the button's state for TalkBack.
    Column(
      modifier = Modifier.fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
    ) {
      OutlinedButton(
        onClick = onDelete,
        enabled = canDelete,
        modifier =
          Modifier.fillMaxWidth().testTag(PlaceEditorTags.DELETE).semantics {
            if (!canDelete) stateDescription = deleteReason
          },
      ) {
        Text(stringResource(R.string.place_editor_delete))
      }
      if (!canDelete) {
        Text(
          text = deleteReason,
          modifier = Modifier.testTag(PlaceEditorTags.DELETE_REASON),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
      }
    }
  }
  if (showSave) {
    // The single primary action of the editor, last in the sheet: a full-width pill at the
    // primary action height with an icon.
    Button(
      onClick = onSave,
      modifier =
        Modifier.fillMaxWidth()
          .heightIn(min = AppTheme.sizes.primaryAction)
          .testTag(PlaceEditorTags.SAVE),
      enabled = draft.name.isNotBlank(),
    ) {
      ButtonIconLabel(
        icon = Icons.Default.Check,
        label = stringResource(R.string.place_editor_save),
        iconModifier = Modifier.testTag(PlaceEditorTags.SAVE_ICON),
      )
    }
  }
}

/**
 * The label stands above the field and not on its outline: it takes two lines in a large font, and
 * the outline leaves a gap for one (#701). A node inside the field carries the label for a screen
 * reader.
 */
@Composable
private fun InventoryNoteField(
  text: String,
  onText: (String) -> Unit,
  onDone: () -> Unit,
  viewportHeight: () -> Int,
) {
  val label = stringResource(R.string.place_editor_inventory_note)
  val input = rememberLimitedInput(text, INVENTORY_NOTE_MAX_LENGTH, onText)
  // A short note needs no counter; it appears only as the field approaches its cap.
  val showsCounter = INVENTORY_NOTE_MAX_LENGTH - text.length <= NOTE_COUNTER_THRESHOLD
  val inView = rememberNoteInView(showsCounter, viewportHeight)
  Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
    Text(
      text = label,
      modifier =
        Modifier.testTag(PlaceEditorTags.INVENTORY_NOTE_LABEL).semantics {
          hideFromAccessibility()
        },
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurface,
    )
    OutlinedTextField(
      value = input.value,
      onValueChange = input.onValueChange,
      visualTransformation = input.followCursor,
      supportingText = {
        Box {
          Column {
            Text(
              text = stringResource(R.string.place_editor_inventory_note_hint),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
            if (showsCounter) {
              Text(
                text =
                  pluralStringResource(
                    R.plurals.place_editor_inventory_note_length,
                    text.length,
                    text.length,
                    INVENTORY_NOTE_MAX_LENGTH,
                  ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
          // The name is not on the field itself: a screen reader would then move the cursor through
          // the name and not through the note. The node is small and on top, because one below a
          // hint of two lines is covered and leaves the accessibility tree.
          Box(Modifier.size(AppTheme.spacing.xs).semantics { contentDescription = label })
        }
      },
      minLines = 3,
      modifier =
        Modifier.fillMaxWidth()
          .testTag(PlaceEditorTags.INVENTORY_NOTE)
          .then(input.plainSemantics)
          .then(inView.modifier)
          .onFocusChanged {
            if (inView.focused && !it.isFocused) onDone()
            inView.focused = it.isFocused
          },
    )
  }
}

/**
 * Shared picker body: type suggestions, pool search and optional custom item. The host supplies the
 * suggestions and results from its own pool, so first-run and Settings see the same control. A host
 * that limits the query passes [maxQueryLength], so the field does not take more (#702).
 */
@Composable
fun ColumnScope.EquipmentPickerBody(
  query: String,
  suggestions: List<EquipmentItemUi>,
  results: List<EquipmentItemUi>,
  selected: Set<EquipmentRef>,
  onQuery: (String) -> Unit,
  onPick: (EquipmentRef) -> Unit,
  onAddCustom: () -> Unit,
  onDone: () -> Unit,
  modifier: Modifier = Modifier,
  markSuggestions: Boolean = true,
  showCustom: Boolean = true,
  maxQueryLength: Int = Int.MAX_VALUE,
) {
  val search = rememberLimitedInput(query, maxQueryLength, onQuery)
  OutlinedTextField(
    value = search.value,
    onValueChange = search.onValueChange,
    label = { Text(stringResource(R.string.place_editor_search)) },
    singleLine = true,
    modifier = Modifier.fillMaxWidth().then(modifier).testTag(PlaceEditorTags.SEARCH),
  )
  if (query.isBlank()) {
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
      verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
    ) {
      suggestions.forEach { item ->
        PickerChip(item, markSuggestions && item.ref in selected, onPick)
      }
    }
  } else {
    IslandGroup(title = null) {
      results.forEach { item ->
        row(item.ref.asText()) {
          IslandRow(
            headline = item.label(),
            leadingContent = {
              ShapedIcon(AppIcons.Dumbbell, modifier = Modifier.islandRowAnchor())
            },
            supportingContent =
              if (item.ref in selected) {
                { StatusBadge(stringResource(R.string.place_editor_added), BadgeTone.Tertiary) }
              } else null,
            modifier = Modifier.testTag(PlaceEditorTags.pickerItem(item.ref)),
            onClick = { onPick(item.ref) },
          )
        }
      }
      if (results.isEmpty() && showCustom) {
        row("custom") {
          IslandRow(
            headline = stringResource(R.string.place_editor_add_custom, query.trim()),
            leadingContent = {
              ShapedIcon(Icons.Default.Add, modifier = Modifier.islandRowAnchor())
            },
            onClick = onAddCustom,
          )
        }
      }
    }
  }
  // The confirm action of the picker is the same primary pill as Save in the place editor.
  Button(
    onClick = onDone,
    modifier =
      Modifier.fillMaxWidth()
        .heightIn(min = AppTheme.sizes.primaryAction)
        .testTag(PlaceEditorTags.PICKER_DONE),
  ) {
    ButtonIconLabel(
      icon = Icons.Default.Check,
      label = stringResource(R.string.place_editor_done),
      iconModifier = Modifier.testTag(PlaceEditorTags.PICKER_DONE_ICON),
    )
  }
}

@Composable
private fun PickerChip(
  item: EquipmentItemUi,
  checked: Boolean,
  onPick: (EquipmentRef) -> Unit,
) {
  FilterChip(
    selected = checked,
    onClick = { onPick(item.ref) },
    label = { Text(item.label()) },
    leadingIcon =
      if (checked) {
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
        selected = checked,
        borderColor = MaterialTheme.colorScheme.outlineVariant,
        selectedBorderColor = MaterialTheme.colorScheme.onSecondaryContainer,
        borderWidth = AppTheme.spacing.xxs,
        selectedBorderWidth = AppTheme.spacing.xxs,
      ),
    modifier =
      Modifier.heightIn(min = AppTheme.sizes.touchTarget)
        .testTag(PlaceEditorTags.pickerItem(item.ref)),
  )
}

/** Built-ins use the shared catalog names; custom items carry the name typed by the user. */
@Composable
fun EquipmentItemUi.label(): String =
  customName
    ?: when (val ref = ref) {
      is EquipmentRef.BuiltIn -> stringResource(ref.equipment.labelRes())
      is EquipmentRef.Custom -> ref.asText()
    }

/** Resolves a ref stored in an inventory using the pool already held in the screen state. */
@Composable
fun EquipmentRef.labelFor(pool: List<EquipmentItemUi>): String =
  when (this) {
    is EquipmentRef.BuiltIn -> stringResource(equipment.labelRes())
    is EquipmentRef.Custom -> pool.firstOrNull { it.ref == this }?.customName ?: asText()
  }

/** Suggestions of the selected type, already excluding bodyweight (F2). */
fun placeSuggestions(type: PlaceType): List<EquipmentItemUi> =
  suggestionsFor(type).map { EquipmentItemUi(it) }

@StringRes
internal fun PlaceType.labelRes(): Int =
  when (this) {
    PlaceType.Gym -> R.string.place_editor_type_gym
    PlaceType.Home -> R.string.place_editor_type_home
    PlaceType.Outdoors -> R.string.place_editor_type_outdoors
    PlaceType.OutdoorPark -> R.string.place_editor_type_outdoor_park
  }

private fun EquipmentStatus.badgeTone() =
  when (this) {
    EquipmentStatus.Available -> BadgeTone.Primary
    EquipmentStatus.Missing -> BadgeTone.Neutral
    EquipmentStatus.Unverified -> BadgeTone.Tertiary
  }

/** Tags shared by both hosts; settings and onboarding tests address the same nodes. */
object PlaceEditorTags {
  const val NAME = "place-sheet-name"
  const val ADD_EQUIPMENT = "place-sheet-add-equipment"
  const val INVENTORY_NOTE = "place-sheet-inventory-note"
  const val INVENTORY_NOTE_LABEL = "place-sheet-inventory-note-label"
  const val DELETE = "place-sheet-delete"
  const val DELETE_REASON = "place-sheet-delete-reason"
  const val SAVE = "place-sheet-save"
  const val SAVE_ICON = "place-sheet-save-icon"
  const val SEARCH = "equipment-picker-search"
  const val PICKER_DONE = "equipment-picker-done"
  const val PICKER_DONE_ICON = "equipment-picker-done-icon"

  fun inventoryItem(ref: EquipmentRef): String = "place-sheet-item:${ref.asText()}"

  fun pickerItem(ref: EquipmentRef): String = "equipment-picker-item:${ref.asText()}"
}

@Preview(name = "Shared equipment picker")
@Composable
private fun EquipmentPickerPreview() {
  AppTheme {
    Surface {
      Column {
        EquipmentPickerBody(
          query = "",
          suggestions = placeSuggestions(PlaceType.Home),
          results = emptyList(),
          selected = emptySet(),
          onQuery = {},
          onPick = {},
          onAddCustom = {},
          onDone = {},
        )
      }
    }
  }
}

@Preview(name = "Shared place editor")
@Composable
private fun PlaceEditorPreview() {
  AppTheme {
    Surface {
      Column {
        PlaceEditorBody(
          draft =
            PlaceDraft(
              id = "gym",
              name = "Gym",
              type = PlaceType.Gym,
              weatherMatters = false,
              inventory =
                mapOf(EquipmentRef.BuiltIn(Equipment.Barbell) to EquipmentStatus.Available),
            ),
          pool = emptyList(),
          onName = {},
          onNameDone = {},
          onType = {},
          onWeather = {},
          onAddEquipment = {},
          onRemoveItem = {},
          onItemStatus = { _, _ -> },
          onInventoryNote = {},
          onInventoryNoteDone = {},
          onDelete = {},
          onSave = {},
        )
      }
    }
  }
}
