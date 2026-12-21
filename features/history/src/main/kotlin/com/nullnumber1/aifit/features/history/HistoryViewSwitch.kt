package com.nullnumber1.aifit.features.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalToggleButton
import androidx.compose.material3.FilledTonalToggleButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.selectableGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.component.ButtonGroupOverflowSlot
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings

internal const val VIEW_SWITCH_CHECK_TAG = "view_switch_check"

/**
 * Connected pair of M3 Expressive toggle buttons for [HistoryView]. The checked option gets a
 * `primary` fill with an `onPrimary` checkmark, as for the other single-choice groups (DESIGN.md).
 * When the labels cannot fit, `ButtonGroup` moves the excess buttons into its overflow menu instead
 * of clipping them at double font scale.
 *
 * The host owns the selection: this switch only reports a click on the unchecked option.
 */
@Composable
internal fun HistoryViewSwitch(
  selected: HistoryView,
  workoutCount: Int?,
  onSelect: (HistoryView) -> Unit,
  modifier: Modifier = Modifier,
) {
  val views = HistoryView.entries
  val labels =
    mapOf(
      HistoryView.Workouts to stringResource(R.string.history_view_workouts),
      HistoryView.Progress to stringResource(R.string.history_view_progress),
    )
  ButtonGroup(
    modifier = modifier.semantics { selectableGroup() },
    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    overflowIndicator = { menuState ->
      // An unshown indicator has no layout area; the key lets layout checks skip its empty node.
      // The explicit size keeps a shown indicator at the 48 dp touch target when space is tight.
      Box(Modifier.semantics { this[ButtonGroupOverflowSlot] = Unit }) {
        ButtonGroupDefaults.OverflowIndicator(
          menuState,
          modifier = Modifier.size(AppTheme.sizes.touchTarget),
        )
      }
    },
  ) {
    views.forEachIndexed { index, view ->
      customItem(
        buttonGroupContent = {
          val checked = view == selected
          FilledTonalToggleButton(
            checked = checked,
            onCheckedChange = { isChecked -> if (isChecked) onSelect(view) },
            shapes = switchShapes(index, views.size),
            colors = switchColors(),
            contentPadding =
              PaddingValues(
                horizontal = AppTheme.spacing.m,
                vertical = AppTheme.spacing.xs,
              ),
            modifier =
              Modifier.heightIn(min = AppTheme.sizes.touchTarget).semantics {
                // A view moved into the overflow menu stays composed with no layout area.
                this[ButtonGroupOverflowSlot] = Unit
                // M3 ToggleButton exposes ToggleableState, not the Selected property.
                set(SemanticsProperties.Selected, checked)
              },
          ) {
            SwitchLabel(view, checked, workoutCount, labels.getValue(view))
          }
        },
        menuContent = { menuState ->
          DropdownMenuItem(
            text = { Text(labels.getValue(view)) },
            onClick = {
              if (view != selected) onSelect(view)
              menuState.dismiss()
            },
            trailingIcon = {
              if (view == selected) Icon(Icons.Filled.Check, contentDescription = null)
            },
          )
        },
      )
    }
  }
}

@Composable
private fun SwitchLabel(view: HistoryView, checked: Boolean, count: Int?, label: String) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
  ) {
    if (checked) {
      Icon(
        imageVector = Icons.Filled.Check,
        contentDescription = null,
        modifier = Modifier.size(AppTheme.sizes.choiceCheck).testTag(VIEW_SWITCH_CHECK_TAG),
      )
    }
    Text(text = label, style = MaterialTheme.typography.labelLarge)
    if (view == HistoryView.Workouts && count != null) {
      Text(text = count.toString(), style = AppTheme.numerals.chip)
    }
  }
}

@Composable
private fun switchShapes(index: Int, count: Int): ToggleButtonShapes {
  val checkedShape = ButtonGroupDefaults.connectedButtonCheckedShape
  return when {
    count == 1 ->
      ToggleButtonShapes(
        shape = checkedShape,
        pressedShape = ToggleButtonDefaults.pressedShape,
        checkedShape = checkedShape,
      )
    index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes(checkedShape = checkedShape)
    index == count - 1 ->
      ButtonGroupDefaults.connectedTrailingButtonShapes(checkedShape = checkedShape)
    else -> ButtonGroupDefaults.connectedMiddleButtonShapes(checkedShape = checkedShape)
  }
}

@Composable
private fun switchColors() =
  FilledTonalToggleButtonDefaults.colors(
    containerColor = MaterialTheme.colorScheme.surfaceContainer,
    contentColor = MaterialTheme.colorScheme.onSurface,
    checkedContainerColor = MaterialTheme.colorScheme.primary,
    checkedContentColor = MaterialTheme.colorScheme.onPrimary,
  )

@Preview(name = "History view switch, workouts")
@Composable
private fun WorkoutsSwitchPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
    Surface { HistoryViewSwitch(HistoryView.Workouts, 12, {}) }
  }
}

@Preview(name = "History view switch, progress")
@Composable
private fun ProgressSwitchPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Dark)) {
    Surface { HistoryViewSwitch(HistoryView.Progress, null, {}) }
  }
}
